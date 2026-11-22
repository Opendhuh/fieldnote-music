/** @type {import('tailwindcss').Config} */
export default {
  content: ["./index.html", "./src/**/*.{js,ts,jsx,tsx}"],
  theme: {
    extend: {
      colors: {
        canvas: "rgb(var(--fn-canvas, 228 232 236) / <alpha-value>)",
        raised: "rgb(var(--fn-raised, 238 241 245) / <alpha-value>)",
        recessed: "rgb(var(--fn-recessed, 220 225 230) / <alpha-value>)",
        charcoal: "#1C1D1F",
        limeSignal: "var(--fn-accent, #D4F542)",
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
