// Exercise production Angular bundles in Chrome without a live bank or credentials.
import { chromium } from 'playwright-core';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { join } from 'node:path';

const browser = await chromium.launch({ channel: 'chrome', headless: true });
const employees = Array.from({ length: 12 }, (_, i) => ({
  id: String(i),
  employee_number: 'NB-' + i,
  email: 'staff' + i + '@testuser.com',
  role_code: 'BM',
  status: 'ACTIVE',
  branch_code: 'Central',
}));
try {
  for (const portal of ['customer', 'employee']) {
    const employee = portal === 'employee';
    const page = await browser.newPage();
    const errors = [];
    page.on('pageerror', (error) => errors.push(error.message));
    page.setDefaultTimeout(6000);
    let restricted = false;
    await page.route('**/*', async (route) => {
      const path = new URL(route.request().url()).pathname;
      if (path.startsWith('/api/')) {
        let json = [];
        if (path === '/api/v1/me')
          json = {
            role: 'OM',
            employeeNumber: 'NB-100',
            branchId: null,
            nextScreen: restricted ? 'APPLICATION_STATUS' : 'BANKING',
            permittedActions: [
              'MANAGE_OWN_SESSIONS',
              ...(restricted
                ? ['VIEW_OWN_APPLICATION']
                : employee
                  ? ['MANAGE_STAFF', 'MANAGE_BRANCHES', 'APPROVE_STAFF_RECOVERY']
                  : ['VIEW_BANKING_DASHBOARD', 'VERIFY_TRANSACTION']),
            ],
          };
        if (path.endsWith('/sessions/status'))
          json = { reference: 'demo', expiresAt: new Date(Date.now() + 300000) };
        if (path.endsWith('/login-history')) json = { items: [], denials: [] };
        if (path.endsWith('/employees')) json = employees;
        return route.fulfill({ json });
      }
      const file = path === '/access' ? 'index.html' : path.slice(1);
      if (!/^[\w.-]+$/.test(file)) return route.abort();
      try {
        const body = await readFile(join('dist', portal + '-portal', 'browser', file));
        const contentType = file.endsWith('.js')
          ? 'text/javascript'
          : file.endsWith('.css')
            ? 'text/css'
            : 'text/html';
        await route.fulfill({ body, contentType });
      } catch {
        await route.fulfill({ status: 404 });
      }
    });
    const nav = page.getByRole('navigation', { name: 'Main' });
    for (const width of [1280, 360]) {
      await page.setViewportSize({ width, height: 860 });
      await page.goto('http://127.0.0.1/access');
      await page.locator('.hero').waitFor();
      if (process.env.NB_SCREEN_DIR)
        await page.screenshot({ path: join(process.env.NB_SCREEN_DIR, portal + width + '.png') });
      await page.getByLabel('Appearance').selectOption('dark');
      await page.locator('html.nb-dark').waitFor();
      for (const [name, selector] of employee
        ? [
            ['Branches', 'nb-branches'],
            ['Staff', 'nb-staffing'],
            ['Approvals', 'nb-approvals'],
            ['Security settings', 'nb-session-controls section'],
          ]
        : [
            ['Payment verification', 'nb-payment-verification'],
            ['Security settings', 'nb-session-controls section'],
          ]) {
        await nav.getByRole('link', { name, exact: true }).click();
        await page.locator(selector).waitFor();
        if (name === 'Staff') {
          await page.getByRole('button', { name: 'Next', exact: true }).first().click();
          await page.getByLabel('Find staff').fill('staff11@');
          await page.getByText('staff11@testuser.com', { exact: false }).first().waitFor();
          await page.locator('summary').filter({ hasText: 'staff11@testuser.com' }).click();
          await page.locator('details[open]').getByLabel('Reason', {exact:true}).fill('Fixture');
          await page.getByRole('button', {name:'Terminate', exact:true}).click();
          await page.getByRole('dialog').getByRole('button', {name:'Cancel'}).click();
          assert.equal(await page.getByRole('dialog').count(), 0);
          assert.equal(
            await page.locator('nb-staffing summary').filter({ hasText: '@testuser.com' }).count(),
            1,
          );
        }
        assert.ok(
          await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
          name + ' overflow at ' + width,
        );
      }
      await nav.getByRole('link', { name: 'Overview' }).click();
      await page.locator('.hero').waitFor();
      await page.getByLabel('Appearance').selectOption('light');
    }
    restricted = true;
    await page.goto('http://127.0.0.1/access');
    await page.locator('.hero').waitFor();
    assert.equal(await nav.getByRole('link').count(), 2);
    assert.deepEqual(errors, []);
    console.log(portal + ' desktop, mobile, navigation, theme and restricted actions passed');
    await page.close();
  }
} finally {
  await browser.close();
}
