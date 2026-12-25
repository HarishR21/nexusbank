// Called only by the disposable integration harness. No persistent profiles, traces or screenshots.
import { chromium } from 'playwright-core';
import { setTimeout as wait } from 'node:timers/promises';

export async function browserChecks({ origin, employee, staff, code, mail, applicant, stage }) {
  const browser = await chromium.launch({ channel: 'chrome', headless: true });
  async function password(page, user, login) {
    await page.locator('input[name=username]').fill(login);
    await page.locator('input[name=password]').fill(user.credentials[0].value);
    await page.locator('input[name=password]').press('Enter');
    await page.locator('input[name=code]').waitFor();
  }
  async function verify(page, value) {
    await page.locator('input[name=code]').fill(value);
    await page.locator('input[name=code]').press('Enter');
  }
  async function tabs(page, portal, heading) {
    stage('open second tab for '+heading);
    const other = await page.context().newPage();
    await other.goto(portal+'/access');
    await other.getByRole('heading', { name: heading }).waitFor();
    stage('cross-tab sign-out for '+heading);
    await page.getByRole('button', { name: 'Sign out', exact: true }).click();
    for (const tab of [page,other]) {
      await tab.getByRole('link', { name: /Sign in/ }).waitFor();
      if ((await tab.request.get(portal+'/api/v1/me')).status()!==401) throw Error('session survived logout');
    }
  }
  async function findMail(address, pattern) {
    for (let i=0;i<24;i++) {
      const messages = await (await fetch(mail+'/api/v1/messages')).json();
      for (const message of messages.messages.filter(m=>m.To.some(t=>t.Address===address))) {
        const data = await (await fetch(mail+'/api/v1/message/'+message.ID)).json();
        const match = data.Text.match(pattern);
        if (match) return match[1];
      }
      await wait(250);
    }
    throw Error('Synthetic mail missing');
  }

  async function resetChecks() {
    const reset = await browser.newPage();
    stage('password recovery request');
    await reset.goto(origin+'/auth/login');
    const issuer = new URL(reset.url()).origin;
    await reset.getByRole('link',{name:/forgot.*password/i}).click();
    const username = reset.locator('input[name=username]');
    await username.fill(applicant.email);
    await username.press('Enter');
    const link = await findMail(applicant.email, /(http:\/\/127\.0\.0\.1:\d+\/realms\/customers\/login-actions\/action-token\?[^\s<>]+)/);
    if(new URL(link).origin!==issuer) throw Error('Unexpected recovery issuer');
    stage('reset challenge');
    await reset.goto(link);
    await reset.locator('input[name=code]').waitFor();
    const otp = await findMail(applicant.email,/sign-in code is (\d{6})/);
    await verify(reset,otp);
    stage('password screening');
    const next = reset.locator('input[name=password-new]');
    const confirm = reset.locator('input[name=password-confirm]');
    async function enter(value) {
      await next.fill(value);
      await confirm.fill(value);
      await Promise.all([reset.waitForNavigation(),confirm.press('Enter')]);
    }
    await enter('aaaaaaaaaaaaaaaaaaaaa');
    await next.waitFor();
    stage('single-use password reset');
    await enter(crypto.randomUUID()+crypto.randomUUID());
    if (await next.count()) throw Error('Reset failed');
    await findMail(applicant.email,/(Your password changed)/);
    const replay = await browser.newPage();
    await replay.goto(link);
    if (await replay.locator('input[name=code],input[name=password-new]').count()) throw Error('Reset replay');
    console.log('Password screening, verified reset, alert and replay denial passed');
  }

  async function employeeLogin(identifier) {
    const context = await browser.newContext();
    const page = await context.newPage();
    await page.goto(employee);
    stage('staff password and TOTP prompt');
    await password(page,staff,identifier);
    if (Date.now()%30000>26000) await wait(4200);
    stage('staff callback and permission lookup');
    await verify(page,code());
    await page.getByRole('heading',{name:'Operations Manager dashboard'}).waitFor();
    stage('staff directory authorization');
    for (const path of ['branches', 'staff/employees', 'staff/requests', 'staff/transfers']) {
      const list = await page.request.get(employee+'/api/v1/'+path);
      if (!list.ok() || !Array.isArray(await list.json().catch(()=>null))) {
        console.error('Directory response',path,list.status());
        process.exitCode = 1;
      }
    }
    stage('staff inbox authorization');
    const response = page.waitForResponse(r => new URL(r.url()).pathname === '/api/v1/staff/approvals');
    await page.getByRole('navigation',{name:'Main'}).getByRole('link',{name:'Approvals'}).click();
    const inbox = await response;
    if (!inbox.ok() || !Array.isArray(await inbox.json().catch(()=>null))) {
      console.error('Approval queue response',inbox.status(),inbox.headers()['content-type']);
      process.exitCode = 1;
    }
    await page.getByRole('link',{name:'Overview',exact:true}).first().click();
    await page.getByRole('heading',{name:'Operations Manager dashboard'}).waitFor();
    return page;
  }
  try {
    stage('customer browser sign-in');
    const customer = await browser.newContext();
    const page = await customer.newPage();
    await page.goto(origin);
    stage('customer password and OTP prompt');
    await password(page,applicant,applicant.email);
    let otp;
    for(let i=0;i<20 && !otp;i++) {
      const messages = await (await fetch(mail+'/api/v1/messages')).json();
      for (const item of messages.messages.filter(m=>m.To.some(t=>t.Address===applicant.email))) {
        const data = await (await fetch(mail+'/api/v1/message/'+item.ID)).json();
        otp = data.Text.match(/\b\d{6}\b/)?.[0];
        if (otp) break;
      }
      if (!otp) await wait(250);
    }
    if (!otp) throw Error('customer challenge missing');
    stage('customer callback and application status');
    await verify(page,otp);
    await page.getByRole('heading',{name:'Application status'}).waitFor();
    stage('customer browser logout');
    await tabs(page,origin,'Application status');
    console.log('Customer browser login and cross-tab logout passed');
    await page.context().close();
    stage('employee browser email sign-in');
    const first = await employeeLogin(staff.email);
    stage('employee ID replacement');
    await wait(31000-Date.now()%30000);
    const second = await employeeLogin(staff.username);
    stage('previous staff session denial');
    const stale = await first.request.get(employee+'/api/v1/staff/approvals');
    if (![401,403].includes(stale.status())) throw Error('previous staff access retained');
    stage('staff session alert');
    const messages = await (await fetch(mail+'/api/v1/messages')).json();
    let alerted = false;
    for(const item of messages.messages.filter(m=>m.To.some(t=>t.Address===staff.email))) {
      const data = await (await fetch(mail+'/api/v1/message/'+item.ID)).json();
      if (data.Text.includes('previous portal session')) alerted=true;
    }
    if (!alerted) throw Error('replacement alert missing');
    stage('employee browser logout');
    await tabs(second,employee,'Operations Manager dashboard');
    console.log('Employee browser email and ID sign-in, replacement, alert, inbox and cross-tab logout passed');
    await resetChecks();
  } catch (error) {
    for(const context of browser.contexts()) {
      for(const page of context.pages()) {
        const state = await page.evaluate(() => ({
          path: location.pathname.split('/').slice(-1)[0].replace(/[^a-z-]/gi,'').slice(0,30),
          password:!!document.querySelector('input[name=password]'),
          challenge:!!document.querySelector('input[name=code]'),
          login:!!document.querySelector('a[href="/auth/login"]'),
          dashboard:!!document.querySelector('nb-session-controls'),
          error:!!document.querySelector('#kc-error-message,[role=alert]'),
        })).catch(()=>null);
        if(state) console.error('Browser state',state);
      }
    }
    // Playwright call logs may contain typed fields. Emit only the failure class.
    throw Error(error.name==='TimeoutError' ? 'Browser step timed out' : 'Browser assertion failed');
  } finally {
    await browser.close();
  }
}
