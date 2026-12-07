import fs from 'node:fs';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const { chromium } = require(
  'C:/Users/Gokulraj A R/.gemini/antigravity/brain/9068f037-ba91-48b6-9f78-922121178097/scratch/pw/node_modules/playwright-core',
);

const BASE_URL = process.env.ULO_FRONTEND_URL || 'http://localhost:5173';
const LOGIN_EMAIL = process.env.ULO_AUDIT_EMAIL || 'orchestrator.hr.demo@gmail.com';
const LOGIN_PASSWORD = process.env.ULO_AUDIT_PASSWORD || 'TechNovaAdmin2026!';

const CHROME_PATHS = [
  'C:/Program Files/Google/Chrome/Application/chrome.exe',
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
];
const executablePath = CHROME_PATHS.find((p) => fs.existsSync(p));
if (!executablePath) throw new Error('Chrome/Edge executable not found.');

const PUBLIC_ROUTES = ['/', '/login'];
const APP_ROUTES = [
  '/dashboard',
  '/people',
  '/approvals',
  '/access',
  '/workflows',
  '/policies',
  '/audit',
  '/residue',
  '/integrations',
  '/reports',
  '/settings',
];

const VIEWPORTS = [
  { width: 1440, height: 900 },
  { width: 390, height: 844 },
];

async function scanPage(page, route, vp) {
  return page.evaluate(
    ({ rt, width }) => {
      const confirmed = [];
      const potential = [];

      const text = document.body?.innerText || '';
      const confirmedPatterns = [
        { name: 'undefined_literal', re: /\bundefined\b/g },
        { name: 'nan_literal', re: /\bNaN\b/g },
        { name: 'object_object', re: /\[object Object\]/g },
        { name: 'lorem_ipsum', re: /\bLorem ipsum\b/gi },
        { name: 'replacement_char', re: /\uFFFD/g },
        { name: 'literal_html_entity', re: /&(amp|nbsp|lt|gt);/g },
        { name: 'unresolved_mustache', re: /\{\{[^}]+\}\}/g },
        { name: 'unresolved_template', re: /\$\{[^}]+\}/g },
        { name: 'markdown_heading', re: /^#{2,4}\s/gm },
      ];

      for (const pat of confirmedPatterns) {
        const matches = text.match(pat.re);
        if (matches && matches.length > 0) {
          confirmed.push({ type: pat.name, samples: matches.slice(0, 3) });
        }
      }

      const potentialPatterns = [
        { name: 'todo_fixme', re: /\b(TODO|FIXME|PLACEHOLDER)\b/g },
        { name: 'coming_soon', re: /\bComing soon\b/gi },
        { name: 'mojibake', re: /[ÃÂ][\x80-\xBF]/g },
      ];
      for (const pat of potentialPatterns) {
        const matches = text.match(pat.re);
        if (matches && matches.length > 0) {
          potential.push({ type: pat.name, samples: matches.slice(0, 3) });
        }
      }

      // Broken images
      const brokenImages = Array.from(document.querySelectorAll('img'))
        .filter((img) => !img.complete || img.naturalWidth === 0)
        .map((img) => img.getAttribute('src') || 'img');
      if (brokenImages.length > 0) {
        confirmed.push({ type: 'broken_images', samples: brokenImages });
      }

      // Empty accessible buttons
      const emptyButtons = Array.from(document.querySelectorAll('button'))
        .filter((btn) => {
          const style = getComputedStyle(btn);
          if (style.display === 'none' || style.visibility === 'hidden') return false;
          const label =
            btn.innerText.trim() ||
            btn.getAttribute('aria-label')?.trim() ||
            btn.getAttribute('title')?.trim() ||
            '';
          return label.length === 0;
        })
        .map((btn) => btn.outerHTML.slice(0, 80));
      if (emptyButtons.length > 0) {
        confirmed.push({ type: 'empty_buttons', samples: emptyButtons.slice(0, 3) });
      }

      // Zero-size visible SVGs (skip elements inside hidden responsive containers)
      const brokenSvgs = Array.from(document.querySelectorAll('svg'))
        .filter((svg) => {
          const style = getComputedStyle(svg);
          if (style.display === 'none' || style.visibility === 'hidden') return false;
          if (!svg.checkVisibility || !svg.checkVisibility({ checkVisibilityCSS: true })) {
            return false;
          }
          const rect = svg.getBoundingClientRect();
          return rect.width === 0 || rect.height === 0;
        })
        .map((svg) => svg.getAttribute('class') || 'svg');
      if (brokenSvgs.length > 0) {
        potential.push({ type: 'zero_size_svg', samples: brokenSvgs.slice(0, 3) });
      }

      const overflow = document.documentElement.scrollWidth > window.innerWidth + 1;
      if (overflow) {
        confirmed.push({
          type: 'horizontal_overflow',
          samples: [`scrollWidth=${document.documentElement.scrollWidth} > innerWidth=${window.innerWidth}`],
        });
      }

      return { route: rt, width, confirmed, potential };
    },
    { rt: route, width: vp.width },
  );
}

async function run() {
  const browser = await chromium.launch({ headless: true, executablePath });
  const results = [];
  const consoleErrors = [];
  const failedAssets = [];

  try {
    const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const page = await context.newPage();

    page.on('console', (msg) => {
      if (msg.type() === 'error') {
        consoleErrors.push(msg.text());
      }
    });
    page.on('response', (res) => {
      if (res.status() >= 400 && !res.url().includes('/api/')) {
        failedAssets.push(`${res.status()} ${res.url()}`);
      }
    });

    for (const route of PUBLIC_ROUTES) {
      for (const vp of VIEWPORTS) {
        await page.setViewportSize(vp);
        await page.goto(`${BASE_URL}${route}`, { waitUntil: 'networkidle' });
        await page.waitForTimeout(250);
        results.push(await scanPage(page, route, vp));
      }
    }

    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
    await page.fill('#login-email', LOGIN_EMAIL);
    await page.fill('#login-password', LOGIN_PASSWORD);
    await page.click('button[type="submit"]');
    await page.waitForURL('**/dashboard', { timeout: 15000 });

    for (const route of APP_ROUTES) {
      for (const vp of VIEWPORTS) {
        await page.setViewportSize(vp);
        await page.goto(`${BASE_URL}${route}`, { waitUntil: 'networkidle' });
        await page.waitForTimeout(350);
        results.push(await scanPage(page, route, vp));
      }
    }

    const totalConfirmed = results.reduce((acc, r) => acc + r.confirmed.length, 0);
    const totalPotential = results.reduce((acc, r) => acc + r.potential.length, 0);

    console.log(
      JSON.stringify(
        {
          routesChecked: PUBLIC_ROUTES.length + APP_ROUTES.length,
          viewports: VIEWPORTS.map((v) => v.width),
          totalConfirmed,
          totalPotential,
          consoleErrors,
          failedAssets,
          findings: results.filter((r) => r.confirmed.length > 0 || r.potential.length > 0),
        },
        null,
        2,
      ),
    );

    if (totalConfirmed > 0 || failedAssets.length > 0) {
      process.exitCode = 1;
    }
  } finally {
    await browser.close();
  }
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
