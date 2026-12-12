import { useCallback, useEffect, useState } from "react";
import { readPlayMode, storageKeys } from "../services/storage";
import type { Track } from "../types";

interface QueueState {
  queue: Track[];
  currentIndex: number;
  priorityCount: number;
}

export function useQueue() {
  const [state, setState] = useState<QueueState>({ queue: [], currentIndex: -1, priorityCount: 0 });
  const { queue, currentIndex, priorityCount } = state;
  const [playMode, setPlayMode] = useState(readPlayMode);

  useEffect(() => { localStorage.setItem(storageKeys.playMode, playMode); }, [playMode]);

  const cyclePlayMode = () => {
    setPlayMode((m) => (m === "LIST" ? "SINGLE" : m === "SINGLE" ? "SHUFFLE" : "LIST"));
  };

  const queueNext = useCallback((track: Track) => {
    setState(({ queue, currentIndex, priorityCount }) => {
      const next = [...queue];
      next.splice(currentIndex + 1, 0, track);
      return { queue: next, currentIndex, priorityCount: priorityCount + 1 };
    });
  }, []);

  const removeQueued = useCallback((index: number) => {
    setState((current) => {
      const { queue, currentIndex, priorityCount } = current;
      if (index === currentIndex || !queue[index]) return current;
      const isPriority = index > currentIndex && index <= currentIndex + priorityCount;
      return {
        queue: queue.filter((_, i) => i !== index),
        currentIndex: index < currentIndex ? currentIndex - 1 : currentIndex,
        priorityCount: isPriority ? priorityCount - 1 : priorityCount,
      };
    });
  }, []);

  function nextTrack() {
    if (!queue.length) return null;
    if (priorityCount > 0) return { index: currentIndex + 1, remaining: priorityCount - 1 };
    if (playMode === "SHUFFLE" && queue.length > 1) {
      const next = Math.floor(Math.random() * (queue.length - 1));
      return { index: currentIndex >= 0 && next >= currentIndex ? next + 1 : next, remaining: 0 };
    }
    return { index: (currentIndex + 1) % queue.length, remaining: 0 };
  }

  const previousIndex = currentIndex < 0 ? queue.length - 1 : (currentIndex - 1 + queue.length) % queue.length;
  return {
    ...state, selectQueue: setState, queueNext, removeQueued, nextTrack, previousIndex,
    playMode, setPlayMode, cyclePlayMode,
  };
}
