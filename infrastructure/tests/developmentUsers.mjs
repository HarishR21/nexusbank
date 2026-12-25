// Run in a dedicated Node process. Simulate Keycloak and service-owned SQL bindings.
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import child from 'node:child_process';
import fs from 'node:fs';
import { syncBuiltinESMExports } from 'node:module';

process.env.TARGET_ENV = 'dev';
process.env.NEXUSBANK_CONFIG_DIR = 'synthetic';
process.argv.push('--deployment-dev', '--manager', '--staff');
const secret = randomUUID();
const read = fs.readFileSync;
fs.readFileSync = (file, ...args) => String(file).endsWith('.env.dev')
  ? 'DEPLOY_BOOTSTRAP_PASSWORD=fixture\nSTAFF_CLIENT_SECRET=' + secret : read(file, ...args);
const users = [];
const invitations = [];
let replay = false;
child.execFileSync = (command, args, {input}) => {
  assert.equal(command, 'docker');
  assert.equal(args[2], 'nexusbank-dev');
  if (args.includes('port')) return '127.0.0.1:8490';
  assert.ok(args.includes('psql'));
  if (!replay) return '';
  if (input.includes('SELECT bootstrap_slot')) return '1|' + users[0].id + '\n2|' + users[1].id;
  if (input.startsWith('SELECT identity_subject')) return users[args.includes('customer_migrator') ? 2 : 3].id;
  return '';
};
syncBuiltinESMExports();

let client;
globalThis.fetch = async (url, {method,body}) => {
  const path = url.split('/admin/realms/')[1];
  if (!path) return Response.json({access_token:'fixture'});
  if (['employees','customers'].includes(path))
    return Response.json(JSON.parse(read(new URL('../../backend/keycloak/realms/'+path+'-realm.json',import.meta.url))));
  if (path === 'employees/clients') {
    assert.ok(!client);
    client = {...JSON.parse(body),id:'staff'};
    return new Response();
  }
  if (path.endsWith('clientId=staff-provisioner')) return Response.json(client ? [client] : []);
  if (path.endsWith('clientId=realm-management')) return Response.json([{clientId:'realm-management',id:'management'}]);
  if (path.endsWith('/client-secret')) return Response.json({value:secret});
  if (path.endsWith('/service-account-user')) return Response.json({id:'account'});
  if (path.endsWith('/roles/manage-users')) return Response.json({id:'manage'});
  if (path.includes('/role-mappings/')) return Response.json([{id:'manage'}]);
  if (path.includes('/users?')) return Response.json([]);
  if (path.endsWith('/users') && method === 'POST') {
    const user = {...JSON.parse(body),id:randomUUID()};
    assert.equal(user.credentials, undefined);
    users.push(user);
    return new Response(null,{status:201,headers:{location:url+'/'+user.id}});
  }
  if (path.includes('/execute-actions-email?')) {
    invitations.push(path);
    return new Response();
  }
  const user = users.find(u=>path.endsWith('/users/'+u.id));
  assert.ok(user && method === 'GET');
  return Response.json(user);
};
await import('../bootstrap-local.mjs?first');
assert.deepEqual(users.map(u=>u.email), ['om1','om2','customer','bm'].map(n=>n+'@testuser.com'));
assert.equal(invitations.length,4);
replay = true;
users[0].email = 'om1@example.invalid';
users[1].enabled = false;
await import('../bootstrap-local.mjs?again');
assert.equal(users.length,4);
assert.equal(invitations.length,4);
assert.equal(process.exitCode ?? 0,0);
console.log('Development creation and replay passed');
