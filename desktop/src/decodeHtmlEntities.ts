const htmlEntity = /&(?:#\d{1,7}|#x[\da-f]{1,6}|[a-z][a-z\d]{1,31});/gi;

export function decodeHtmlEntities(text: string): string {
  if (!text.includes("&")) return text;
  let decoder: HTMLTextAreaElement | undefined;
  return text.replace(htmlEntity, (entity) => {
    decoder ??= document.createElement("textarea");
    // Only an entity token enters the parser. The result is rendered as React text.
    decoder.innerHTML = entity;
    return decoder.value;
  });
}
