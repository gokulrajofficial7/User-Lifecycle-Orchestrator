import { useEffect, useState } from 'react';

export type TextScale = 'sm' | 'md' | 'lg';

const TEXT_SCALE_KEY = 'ulo_ui_text_scale';
const HIGH_CONTRAST_KEY = 'ulo_ui_high_contrast';

function readStoredTextScale(): TextScale {
  try {
    const val = window.localStorage.getItem(TEXT_SCALE_KEY);
    if (val === 'sm' || val === 'md' || val === 'lg') return val;
  } catch {
    // Ignore storage access errors
  }
  return 'md';
}

function readStoredHighContrast(): boolean {
  try {
    return window.localStorage.getItem(HIGH_CONTRAST_KEY) === 'true';
  } catch {
    return false;
  }
}

/**
 * Persists accessible UI display preferences (text scale & high contrast) in localStorage
 * without ever touching authentication tokens or business data.
 */
export function useUiPreferences() {
  const [textScale, setTextScale] = useState<TextScale>(readStoredTextScale);
  const [highContrast, setHighContrast] = useState<boolean>(readStoredHighContrast);

  useEffect(() => {
    document.documentElement.setAttribute('data-text-scale', textScale);
    try {
      window.localStorage.setItem(TEXT_SCALE_KEY, textScale);
    } catch {
      // Ignore storage access errors
    }
  }, [textScale]);

  useEffect(() => {
    document.documentElement.classList.toggle('hc', highContrast);
    document.documentElement.setAttribute('data-contrast', highContrast ? 'high' : 'normal');
    try {
      window.localStorage.setItem(HIGH_CONTRAST_KEY, String(highContrast));
    } catch {
      // Ignore storage access errors
    }
  }, [highContrast]);

  return {
    textScale,
    setTextScale,
    highContrast,
    toggleHighContrast: () => setHighContrast((prev) => !prev),
  };
}
