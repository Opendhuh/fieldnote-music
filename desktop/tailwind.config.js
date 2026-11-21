/** @type {import('tailwindcss').Config} */
export default {
  content: ["./index.html", "./src/**/*.{js,ts,jsx,tsx}"],
  theme: {
    extend: {
      colors: {
        canvas: "#E4E8EC",
        raised: "#EEF1F5",
        recessed: "#DCE1E6",
        charcoal: "#1C1D1F",
        limeSignal: "#D4F542",
        coralSignal: "#E85D4A",
        auroraCyan: "#38E8D5",
        auroraViolet: "#9D7BFF",
      },
      fontFamily: {
        mono: ["'Share Tech Mono'", "'JetBrains Mono'", "'Cascadia Mono'", "Consolas", "monospace"],
      },
    },
  },
  plugins: [],
};
