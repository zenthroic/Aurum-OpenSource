/** @type {import('tailwindcss').Config} */
// Design tokens. The "master CSS" lives in src/style.css and reads the same values
// through CSS variables, so re-theming = change the scales below + the variables in style.css.
export default {
  content: ['./index.html', './src/**/*.{vue,ts}'],
  darkMode: 'class',
  theme: {
    extend: {
      colors: {
        // Cool-neutral scale (Linear-like). Light: 50 page / white surface / 200 borders.
        // Dark: 950 page / 900 surface / 800-700 borders.
        neutral: {
          50: '#f3f7f6',
          100: '#ebf1f0',
          200: '#dce5e4',
          300: '#c5d2d1',
          400: '#8a9a9c',
          500: '#6f7c80',
          600: '#475558',
          700: '#263233',
          800: '#182021',
          900: '#0f1415',
          950: '#060a0a',
        },
        // Status colours shared with the Android app (ok / warn / bad).
        emerald: { 50: '#effaf2', 100: '#d6f2de', 200: '#aee4bd', 300: '#86efac', 400: '#4ade80', 500: '#2e9e4f', 600: '#23803f', 700: '#1b6a34', 800: '#14522a', 900: '#0f3d20' },
        rose: { 50: '#fff1f1', 100: '#ffe1e2', 200: '#fdc4c6', 300: '#f7a3a6', 400: '#f07378', 500: '#e5484d', 600: '#d13a40', 700: '#b32d33', 800: '#8f2429', 900: '#6e1c20' },
        amber: { 50: '#fff8ec', 100: '#feefd0', 200: '#fbdda0', 300: '#f3cd85', 400: '#eab34a', 500: '#d9961a', 600: '#b87a0f', 700: '#946009', 800: '#704806', 900: '#523404' },
        // Single accent: teal. 700 = light-theme brand (#0F766E), 400 = dark-theme brand (#2DD4BF).
        // Change this scale to re-theme the whole app.
        brand: {
          50: '#f0fdfa',
          100: '#ccfbf1',
          200: '#99f6e4',
          300: '#5eead4',
          400: '#2dd4bf',
          500: '#2dd4bf',
          600: '#0f766e',
          700: '#115e59',
          800: '#134e4a',
          900: '#042f2e',
        },
      },
      fontFamily: {
        sans: [
          '"Inter Variable"',
          'Inter',
          'ui-sans-serif',
          'system-ui',
          '-apple-system',
          '"Segoe UI"',
          'Roboto',
          '"Helvetica Neue"',
          'Arial',
          'sans-serif',
        ],
        mono: ['"JetBrains Mono Variable"', '"JetBrains Mono"', 'ui-monospace', 'SFMono-Regular', 'Menlo', 'Consolas', 'monospace'],
      },
      borderRadius: {
        DEFAULT: '6px',
        md: '8px',
        lg: '12px',
        xl: '16px',
        '2xl': '20px',
      },
      boxShadow: {
        card: '0 0 0 1px rgb(16 24 26 / 0.04), 0 1px 2px rgb(16 24 26 / 0.04), 0 6px 16px -8px rgb(16 24 26 / 0.08)',
        pop: '0 0 0 1px rgb(16 24 26 / 0.06), 0 24px 56px -12px rgb(16 24 26 / 0.32), 0 8px 20px -8px rgb(16 24 26 / 0.16)',
        glow: '0 0 0 1px rgb(15 118 110 / 0.35), 0 8px 24px -6px rgb(15 118 110 / 0.45)',
      },
      transitionTimingFunction: {
        out: 'cubic-bezier(0.16, 1, 0.3, 1)',
      },
    },
  },
  plugins: [],
}
