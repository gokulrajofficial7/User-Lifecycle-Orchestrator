import { describe, it, expect } from 'vitest';

describe('Scaffold', () => {
  it('should resolve @ alias imports', async () => {
    const app = await import('@/App');
    expect(app.default).toBeDefined();
  });

  it('should have env variable defined', () => {
    expect(import.meta.env.VITE_API_BASE_URL).toBeDefined();
  });
});
