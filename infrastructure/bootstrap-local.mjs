import { readFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

import { parseEnv } from 'node:util';
import { join } from 'node:path';

const development = process.argv.includes('--deployment-dev');
if (development && process.env.TARGET_ENV !== 'dev') throw Error('Development only');
const settings = development ? join(process.env.NEXUSBANK_CONFIG_DIR, '.env.dev') : null;
const files = development
  ? ['-p','nexusbank-dev','--env-file',settings,'-f','compose.prod.yml','-f','compose.override.yml','-f','compose.hosted.yml']
  : ['-p','infrastructure','-f','compose.yml','-f','compose.override.yml'];
function compose(args, input) {
  return execFileSync('docker', ['compose', ...files, '--profile', 'full', ...args], {
    cwd: fileURLToPath(new URL('.', import.meta.url)), encoding: 'utf8', input,
    stdio: ['pipe', 'pipe', 'pipe'],
  }).trim();
}

function sql(service, statement) {
  return compose(['exec', '-T', 'postgres', 'psql', '-XqAt', '-v', 'ON_ERROR_STOP=1',
    '-U', service + '_migrator', '-d', 'nexusbank_' + service], statement + '\n');
}

const uuid = /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/;
const people = [
  {realm: 'employees', email: 'om1@testuser.com', name: 'One'},
  {realm: 'employees', email: 'om2@testuser.com', name: 'Two'},
  {realm: 'customers', email: 'customer@testuser.com', name: 'Customer'},
];
const customer = '9e311d6f-e870-4c69-96db-30c6eaf31526';

const managerId = 'eb25441f-7be0-487b-b768-1c22e730962d';
if (process.argv.includes('--manager')) {
  people.push({realm:'employees', email:'bm@testuser.com', name:'Manager'});
}

// Optional local fixture only. Never change employment or current branch on replay.
function seedManager(person, origin) {
  sql('core', `
    BEGIN;
    INSERT INTO organization.employees(id,email,role_code,approval_id)
      VALUES ('${managerId}','${person.email}','BM','ba5d8d01-929d-44ae-bbaf-c20d32f85890')
      ON CONFLICT (id) DO NOTHING;
    WITH created AS (
      INSERT INTO organization.employee_identities(id,employee_id,identity_issuer,identity_subject,activation_status)
        VALUES (gen_random_uuid(),'${managerId}','${origin}/realms/employees','${person.id}','INVITATION_PENDING')
        ON CONFLICT (employee_id) DO NOTHING RETURNING id
    )
    INSERT INTO organization.employee_invitations(id,identity_id,purpose,status,provider_reference)
      SELECT gen_random_uuid(),id,'ACTIVATION','PENDING','${person.id}' FROM created;
    DO $$ BEGIN
      IF NOT EXISTS (SELECT FROM organization.employees e JOIN organization.employee_identities i
          ON i.employee_id=e.id WHERE e.id='${managerId}' AND e.role_code='BM' AND e.email='${person.email}'
          AND i.identity_issuer='${origin}/realms/employees' AND i.identity_subject='${person.id}') THEN
        RAISE EXCEPTION 'Local manager identity conflict';
      END IF;
    END $$;
    COMMIT;`);
}

async function bootstrap() {
  const config = development ? parseEnv(readFileSync(settings,'utf8')) : process.env;
  const password = development ? config.DEPLOY_BOOTSTRAP_PASSWORD : config.LOCAL_BOOTSTRAP_PASSWORD;
  delete process.env.LOCAL_BOOTSTRAP_PASSWORD;
  if (!password) throw new Error('Supply the local Keycloak administrator password in this session.');
  const published = compose(['port', 'keycloak', '8080']);
  if (!/^127\.0\.0\.1:\d+$/.test(published)) throw new Error('Expected a loopback Keycloak port.');
  const origin = 'http://' + published;
  const token = await fetch(origin + '/realms/master/protocol/openid-connect/token', {
    method: 'POST', redirect: 'error',
    body: new URLSearchParams({client_id:'admin-cli', grant_type:'password', password,
      username:development ? 'deployment-bootstrap' : process.env.LOCAL_BOOTSTRAP_USERNAME || 'local-bootstrap'}),
  });
  if (!token.ok) throw new Error('Local administrator login failed. Check the existing master realm.');
  const {access_token} = await token.json();

  async function admin(path, method = 'GET', body) {
    const response = await fetch(origin + '/admin/realms/' + path, {
      method, redirect:'error', body:JSON.stringify(body),
      headers:{Authorization:'Bearer ' + access_token, 'Content-Type':'application/json'},
    });
    if (!response.ok) throw new Error('Local Keycloak ' + method + ' failed (' + response.status + ').');
    return method === 'GET' ? response.json() : response;
  }

  // Import skips existing realms. Only the explicit local policy command can change them.
  const sync = process.argv.includes('--sync-policies');
  for (const name of ['employees','customers']) {
    const defaults = JSON.parse(readFileSync(new URL('../backend/keycloak/realms/'+name+'-realm.json',import.meta.url)));
    const keys = ['otpPolicyType','otpPolicyPeriod','otpPolicyDigits','otpPolicyAlgorithm',
      'otpPolicyInitialCounter','otpPolicyLookAheadWindow','otpPolicyCodeReusable'];
    let actual = await admin(name);
    if (sync) {
      const policy = actual.passwordPolicy || '';
      const previous = defaults.passwordPolicy.replace(' and nexusScreen(undefined)','');
      if (policy!==previous && policy!==defaults.passwordPolicy) {
        throw new Error('Custom password policy detected in '+name+'. Reconcile it manually.');
      }
      const update = Object.fromEntries(keys.map(key=>[key,defaults[key]]));
      await admin(name,'PUT',{...update,passwordPolicy:defaults.passwordPolicy});
      actual = await admin(name);
    }
    if (keys.some(key=>actual[key]!==defaults[key])) {
      throw new Error('Review the '+name+' OTP policy against the realm file before provisioning.');
    }
    if (!actual.passwordPolicy?.includes('nexusScreen')) {
      if (sync) throw new Error('Password screening unavailable for '+name);
      console.warn(name+' has not enabled the new password screen. See the local upgrade guide.');
    }
  }
  if (sync) {
    console.log('Local realm policies checked. No accounts or invitations were provisioned.');
    return;
  }

  if (development) {
    for (const realm of ['employees','customers']) {
      const smtp = (await admin(realm)).smtpServer;
      if (smtp?.host !== 'mailpit' || String(smtp.port) !== '1025')
        throw Error('Development activation requires Mailpit');
    }
  }

  // Explicit local operator setup. Never rotate or grant rights to a different existing client.
  if (process.argv.includes('--staff')) {
    const secret = config.STAFF_CLIENT_SECRET;
    if (!secret || secret.length < 32) throw new Error('Supply a dedicated local STAFF_CLIENT_SECRET.');
    const clients = 'employees/clients';
    const lookup = async id => (await admin(clients + '?clientId=' + id)).find(c => c.clientId === id);
    let client = await lookup('staff-provisioner');
    if (!client) {
      await admin(clients, 'POST', {
        clientId:'staff-provisioner', secret, protocol:'openid-connect', enabled:true,
        publicClient:false, serviceAccountsEnabled:true, standardFlowEnabled:false,
        directAccessGrantsEnabled:false, implicitFlowEnabled:false,
      });
      client = await lookup('staff-provisioner');
    }
    if (!client?.serviceAccountsEnabled || client.publicClient || client.standardFlowEnabled ||
        client.directAccessGrantsEnabled || client.implicitFlowEnabled ||
        (await admin(clients + '/' + client.id + '/client-secret')).value !== secret)
      throw new Error('Existing staff provisioner requires operator review.');
    const account = await admin(clients + '/' + client.id + '/service-account-user');
    const management = await lookup('realm-management');
    const role = await admin(clients + '/' + management.id + '/roles/manage-users');
    const mapping = 'employees/users/' + account.id + '/role-mappings/clients/' + management.id;
    if (!(await admin(mapping)).some(r => r.id === role.id)) await admin(mapping, 'POST', [role]);
  }

  // Only reuse previously bound subjects. An email match alone cannot grant OM access.
  const existing = sql('core', `
    SELECT bootstrap_slot, identity_subject FROM organization.employees e
    JOIN organization.employee_identities i ON i.employee_id=e.id
    WHERE bootstrap_slot IS NOT NULL ORDER BY bootstrap_slot;`);
  const bound = new Map(existing.split('\n').map(line => line.trim().split('|')));
  bound.set('3', sql('customer', `SELECT identity_subject FROM customer.customer_identities
    WHERE customer_id='${customer}';`));
  if (people[3]) {
    bound.set('4', sql('core', `SELECT identity_subject FROM organization.employee_identities
      WHERE employee_id='${managerId}';`));
  }
  for (const [index, person] of people.entries()) {
    const {realm, name} = person;
    const slot = String(index + 1);
    const path = realm + '/users';
    const subject = bound.get(slot);
    if (subject) {
      if (!uuid.test(subject)) throw Error('Invalid bound subject');
      const user = await admin(path + '/' + subject);
      if (user.id !== subject || ![person.email, person.email.replace('@testuser.com','@example.invalid')].includes(user.email))
        throw Error('Existing identity needs operator review at slot ' + slot);
      person.email = user.email;
      person.id = subject;
      if (!process.argv.includes('--resend') || user.emailVerified || !user.enabled) continue;
    }
    const email = person.email;
    const matches = await admin(path + '?exact=true&email=' + encodeURIComponent(email));
    person.actions = ['VERIFY_EMAIL', 'UPDATE_PASSWORD'];
    if (realm === 'employees') person.actions.push('CONFIGURE_TOTP');
    if (matches.length) {
      const [user] = matches;
      const known = bound.get(slot) || process.env['LOCAL_RESUME_SUBJECT_' + slot];
      if (matches.length !== 1 || user.email !== email || user.id !== known || !user.enabled)
        throw new Error('Unrecognized or disabled local identity for slot ' + slot + '. Review before resuming.');
      person.id = user.id;
      person.send = !bound.get(slot) || (process.argv.includes('--resend') && !user.emailVerified);
    } else {
      if (bound.get(slot)) throw new Error('Missing previously bound identity at slot ' + slot);
      const created = await admin(path, 'POST', {username:email, email, firstName:'Sample',
        lastName:name, enabled:true, emailVerified:false, requiredActions:person.actions});
      person.id = created.headers.get('location')?.split('/').pop();
      person.send = true;
    }
    if (!uuid.test(person.id)) throw new Error('Invalid local subject.');
  }

  const [one, two, client] = people;
  sql('core', `SELECT organization.bootstrap_managers('${origin}/realms/employees',
    ARRAY['${one.email}','${two.email}'], ARRAY['${one.id}','${two.id}']::uuid[]);`);
  sql('customer', `
    BEGIN;
    INSERT INTO customer.customers(id,status) VALUES ('${customer}','ACTIVE') ON CONFLICT (id) DO NOTHING;
    INSERT INTO customer.customer_identities(id,customer_id,identity_issuer,identity_subject,digital_banking_status)
      VALUES (gen_random_uuid(),'${customer}','${origin}/realms/customers','${client.id}','ACTIVE')
      ON CONFLICT (customer_id) DO NOTHING;
    DO $$ BEGIN
      IF NOT EXISTS (SELECT FROM customer.customer_identities WHERE customer_id='${customer}'
          AND identity_issuer='${origin}/realms/customers' AND identity_subject='${client.id}') THEN
        RAISE EXCEPTION 'Local customer identity conflict';
      END IF;
    END $$;
    COMMIT;`);

  if (people[3]) seedManager(people[3], origin);
  for (const person of people.filter(p => p.send)) {
    await admin(person.realm + '/users/' + person.id + '/execute-actions-email?lifespan=86400',
      'PUT', person.actions);
  }
  console.log('Local identities reconciled. Open Mailpit for new activation links.');
}

await bootstrap().catch(error => {
  // Child process errors may include command output. Keep provider and database details private.
  console.error(error.cmd ? 'Local Compose or database operation failed. Check full startup and migrations.' : error.message);
  process.exitCode = 1;
});
