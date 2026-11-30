/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        ink: '#0F172A',
        surface: '#FFFFFF',
        canvas: '#F8FAFC',
        'border-light': '#E2E8F0',
        'border-medium': '#CBD5E1',
        'border-control': '#64748B',
        'primary-text': '#0F172A',
        'text-soft': '#475569',
        'secondary-text': '#64748B',
        accent: '#0F172A',
        'accent-teal': '#0F766E',
        status: {
          'provisioned-text': '#15803D',
          'provisioned-bg': '#DCFCE7',
          'provisioned-dot': '#22C55E',
          'pending-text': '#B45309',
          'pending-bg': '#FEF3C7',
          'pending-dot': '#F59E0B',
          'revoking-text': '#C2410C',
          'revoking-bg': '#FFEDD5',
          'revoking-dot': '#F97316',
          'failed-text': '#B91C1C',
          'failed-bg': '#FEE2E2',
          'failed-dot': '#EF4444',
          'revoked-text': '#475569',
          'revoked-bg': '#F1F5F9',
          'revoked-dot': '#94A3B8',
          'syncing-text': '#0F766E',
          'syncing-bg': '#CCFBF1',
          'syncing-dot': '#14B8A6',
        },
      },
      fontFamily: {
        sans: ['Geist Sans', 'system-ui', 'sans-serif'],
        serif: ['Instrument Serif', 'Georgia', 'serif'],
        mono: ['JetBrains Mono Variable', 'monospace'],
      },
      fontSize: {
        'ui-base': ['13px', { lineHeight: '20px' }],
        'mono-sm': ['12px', { lineHeight: '18px' }],
      },
      boxShadow: {
        xs: '0 1px 0 rgba(15,23,42,.04)',
        sm: '0 1px 2px rgba(15,23,42,.06), 0 0 0 1px #E2E8F0',
        md: '0 4px 12px -2px rgba(15,23,42,.08), 0 0 0 1px #E2E8F0',
        float: '0 24px 48px -12px rgba(15,23,42,.18), 0 0 0 1px rgba(15,23,42,.06)',
      },
      borderRadius: {
        sm: '6px',
        md: '10px',
        lg: '16px',
      },
      spacing: {
        sidebar: '232px',
        drawer: '520px',
        node: '280px',
        inspector: '320px',
      },
      width: {
        sidebar: '232px',
        drawer: '520px',
        node: '280px',
        inspector: '320px',
      },
      animation: {
        'live-pulse': 'livePulse 1.6s ease-in-out infinite',
      },
      keyframes: {
        livePulse: {
          '0%, 100%': { opacity: '1' },
          '50%': { opacity: '0.5' },
        },
      },
    },
  },
  plugins: [],
};
