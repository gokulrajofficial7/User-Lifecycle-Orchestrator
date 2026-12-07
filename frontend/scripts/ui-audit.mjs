import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const { chromium } = require(
  'C:/Users/Gokulraj A R/.gemini/antigravity/brain/9068f037-ba91-48b6-9f78-922121178097/scratch/pw/node_modules/playwright-core',
);

const BASE_URL = 'http://localhost:5173';
const SHOT_DIR = path.resolve(
  'C:/Users/Gokulraj A R/OneDrive/Desktop/User Lifecycle Orchestrator/frontend/visual-audit-screenshots',
);
fs.mkdirSync(SHOT_DIR, { recursive: true });

const CHROME_PATHS = [
  'C:/Program Files/Google/Chrome/Application/chrome.exe',
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
];
const executablePath = CHROME_PATHS.find((p) => fs.existsSync(p));
if (!executablePath) throw new Error('Chrome/Edge executable not found.');

const DESKTOP_VIEWPORTS = [
  { width: 1280, height: 800 },
  { width: 1440, height: 900 },
  { width: 1920, height: 1080 },
  { width: 2560, height: 1440 },
];

const EXTRA_VIEWPORTS = [
  { width: 390, height: 844 },
  { width: 768, height: 1024 },
];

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
];

function expectedRootPx(vw) {
  return Math.min(20, Math.max(16, 10 + 0.004167 * vw));
}

async function inspectViewport(page, route, vp, isPublic) {
  return page.evaluate(
    ({ rt, vw, isPub }) => {
      const html = document.documentElement;
      const body = document.body;
      const rootPx = parseFloat(getComputedStyle(html).fontSize);
      const bodyFont = getComputedStyle(body).fontFamily;
      const scrollOverflow = html.scrollWidth > window.innerWidth + 1;

      const utilBar = document.querySelector('div.bg-teal-deep > div');
      const utilH = utilBar ? utilBar.getBoundingClientRect().height : null;

      const header = document.querySelector('header');
      const headerH = header ? header.getBoundingClientRect().height : null;

      let minTextPx = 999;
      const walker = document.createTreeWalker(body, NodeFilter.SHOW_TEXT);
      let n;
      while ((n = walker.nextNode())) {
        if (!n.nodeValue || !n.nodeValue.trim()) continue;
        const el = n.parentElement;
        if (!el) continue;
        const st = getComputedStyle(el);
        if (st.display === 'none' || st.visibility === 'hidden') continue;
        const r = el.getBoundingClientRect();
        if (r.width === 0 || r.height === 0) continue;
        const fsVal = parseFloat(st.fontSize);
        if (fsVal > 0 && fsVal < minTextPx) minTextPx = fsVal;
      }

      let publicContainerPct = null;
      let leftGapRem = null;
      let rightGapRem = null;

      if (isPub) {
        const container = document.querySelector('.container-public');
        if (container) {
          publicContainerPct = (container.getBoundingClientRect().width / vw) * 100;
        } else if (rt === '/login') {
          const grid = document.querySelector('div.grid.flex-1');
          publicContainerPct = grid ? (grid.getBoundingClientRect().width / vw) * 100 : 100;
        }
      } else {
        const sidebar = document.querySelector('aside');
        const main = document.querySelector('main#main-content > div');
        if (sidebar && main) {
          const sbRect = sidebar.getBoundingClientRect();
          const mRect = main.getBoundingClientRect();
          leftGapRem = (mRect.left - sbRect.right) / rootPx;
          rightGapRem = (html.clientWidth - mRect.right) / rootPx;
        }
      }

      return {
        route: rt,
        viewport: `${vw}`,
        rootPx: Number(rootPx.toFixed(2)),
        bodyFontHasIBM: /IBM Plex Sans/i.test(bodyFont),
        minTextRem: minTextPx === 999 ? null : Number((minTextPx / rootPx).toFixed(3)),
        utilRem: utilH ? Number((utilH / rootPx).toFixed(3)) : null,
        headerRem: headerH ? Number((headerH / rootPx).toFixed(3)) : null,
        publicPct: publicContainerPct ? Number(publicContainerPct.toFixed(1)) : null,
        leftGapRem: leftGapRem !== null ? Number(leftGapRem.toFixed(2)) : null,
        rightGapRem: rightGapRem !== null ? Number(rightGapRem.toFixed(2)) : null,
        overflow: scrollOverflow,
      };
    },
    { rt: route, vw: vp.width, isPub: isPublic },
  );
}

async function main() {
  const browser = await chromium.launch({
    executablePath,
    headless: true,
    args: ['--no-sandbox', '--disable-gpu'],
  });

  const rows = [];
  let failures = 0;

  try {
    const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const page = await context.newPage();

    // Audit Public Routes across desktop + mobile/tablet
    for (const route of PUBLIC_ROUTES) {
      for (const vp of [...DESKTOP_VIEWPORTS, ...EXTRA_VIEWPORTS]) {
        await page.setViewportSize(vp);
        await page.goto(`${BASE_URL}${route}`, { waitUntil: 'networkidle' });
        await page.evaluate(() => document.fonts.ready);
        await page.waitForTimeout(250);

        const m = await inspectViewport(page, route, vp, true);
        const expRoot = expectedRootPx(vp.width);
        const isDesktop = vp.width >= 1280;
        const ok =
          Math.abs(m.rootPx - expRoot) <= 0.6 &&
          m.bodyFontHasIBM &&
          !m.overflow &&
          (m.minTextRem === null || m.minTextRem >= 0.8) &&
          (!isDesktop || m.publicPct === null || m.publicPct >= 82);

        if (!ok) failures++;
        rows.push({ ...m, status: ok ? 'PASS' : 'FAIL' });

        if ([390, 768, 1280, 1440, 1920].includes(vp.width)) {
          const slug = route === '/' ? 'landing' : route.slice(1);
          await page.screenshot({ path: path.join(SHOT_DIR, `${slug}-${vp.width}.png`) });
        }
      }
    }

    // Sign in as HR_ADMIN
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
    await page.fill('#login-email', 'orchestrator.hr.demo@gmail.com');
    await page.fill('#login-password', 'TechNovaAdmin2026!');
    await page.click('button[type="submit"]');
    await page.waitForURL('**/dashboard', { timeout: 15000 });

    // Audit All App Routes
    for (const route of APP_ROUTES) {
      for (const vp of [...DESKTOP_VIEWPORTS, ...EXTRA_VIEWPORTS]) {
        await page.setViewportSize(vp);
        await page.goto(`${BASE_URL}${route}`, { waitUntil: 'networkidle' });
        await page.evaluate(() => document.fonts.ready);
        await page.waitForTimeout(450);

        const m = await inspectViewport(page, route, vp, false);
        const expRoot = expectedRootPx(vp.width);
        const isDesktop = vp.width >= 1280;
        const ok =
          Math.abs(m.rootPx - expRoot) <= 0.6 &&
          m.bodyFontHasIBM &&
          !m.overflow &&
          (m.minTextRem === null || m.minTextRem >= 0.8) &&
          (!isDesktop ||
            ((m.leftGapRem === null || m.leftGapRem <= 3.05) &&
              (m.rightGapRem === null || m.rightGapRem <= 3.55)));

        if (!ok) failures++;
        rows.push({ ...m, status: ok ? 'PASS' : 'FAIL' });

        if ([390, 768, 1280, 1440, 1920].includes(vp.width)) {
          const slug = route.slice(1);
          await page.screenshot({ path: path.join(SHOT_DIR, `${slug}-${vp.width}.png`) });
        }
      }
    }

    console.log(
      '| Route | Width | Root px | IBM Plex | Min Text (rem) | Util (rem) | Header (rem) | Public % | L/R Gap (rem) | Overflow | Result |',
    );
    console.log('|---|---:|---:|:---:|---:|---:|---:|---:|:---:|:---:|:---:|');
    for (const r of rows) {
      const gap = r.leftGapRem !== null ? `${r.leftGapRem} / ${r.rightGapRem}` : '-';
      console.log(
        `| ${r.route} | ${r.viewport} | ${r.rootPx} | ${r.bodyFontHasIBM ? 'YES' : 'NO'} | ${r.minTextRem ?? '-'} | ${r.utilRem ?? '-'} | ${r.headerRem ?? '-'} | ${r.publicPct ?? '-'} | ${gap} | ${r.overflow ? 'YES' : 'NO'} | ${r.status} |`,
      );
    }

    console.log(`\nTotal checks: ${rows.length}, Failures: ${failures}`);
    if (failures > 0) process.exitCode = 1;
  } finally {
    await browser.close();
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
