import { spawn, execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync, unlinkSync } from 'node:fs';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { createServer } from 'node:net';
import { createHmac, randomBytes } from 'node:crypto';
import { setTimeout as sleep } from 'node:timers/promises';

const project = process.argv[2];
if (!/^nb-test-[a-f0-9]{32}$/.test(project)) throw Error('Disposable project required');
process.chdir(resolve(import.meta.dirname, '..'));
const children = [];
let stage = 'startup';
let journey = 'setup';
const fixture = resolve('../backend/keycloak/providers/email-otp/target', project+'.json');
const identities = ['applicant','customer'].map(name => ({
  id:crypto.randomUUID(), username:name+'@example.invalid', email:name+'@example.invalid',
  firstName:'Sample',lastName:name,emailVerified:true,enabled:true,
  credentials:[{type:'password',temporary:false,value:randomBytes(32).toString('hex')}]
}));
const realm = JSON.parse(readFileSync('../backend/keycloak/realms/customers-realm.json'));
realm.users = identities;
const staffFile = fixture.replace('.json','-staff.json');
const staffRealm = JSON.parse(readFileSync('../backend/keycloak/realms/employees-realm.json'));
const staffId = crypto.randomUUID();
const secret = crypto.randomUUID().replaceAll('-','');
const staff = {
  id: crypto.randomUUID(), username: 'NB-'+staffId.replaceAll('-','').toUpperCase(),
  email: 'staff@example.invalid', emailVerified:true, enabled:true, firstName:'Sample', lastName:'Manager',
  credentials: [{type:'password',temporary:false,value:randomBytes(32).toString('hex')},
    {type:'otp',userLabel:'Synthetic',secretData:JSON.stringify({value:secret}),
      credentialData:JSON.stringify({subType:'totp',digits:6,counter:0,period:30,algorithm:'HmacSHA1'})}]
};
staffRealm.users = [staff];
const env = {...process.env, CUSTOMER_CLIENT_SECRET:crypto.randomUUID(), REALM_IMPORT:fixture,
  EMPLOYEE_CLIENT_SECRET:crypto.randomUUID(), STAFF_IMPORT:staffFile};
function compose(...args) {
  return execFileSync('docker',['compose','-p',project,'--env-file','.env.example','-f','compose.test.yml',
    '-f','compose.identity.yml',...args],{env,encoding:'utf8',stdio:['ignore','pipe','pipe']}).trim();
}
async function port() {
  const server=createServer();
  await new Promise(done=>server.listen(0,'127.0.0.1',done));
  const value=server.address().port;
  server.close();
  return value;
}
async function ready(url, child) {
  for(let i=0;i<480;i++){
    if(!child && i%15===0 && !compose("ps","--status","running","--services").includes("keycloak")) throw Error("Provider exited");
    if(child && child.exitCode !== null) throw Error('Java startup failed');
    try {if((await fetch(url,{signal:AbortSignal.timeout(2000)})).ok) return;}catch{}
    await sleep(1000);
  }
  throw Error('Service readiness timeout');
}
async function boot(service,origin,profiles='identity',extra={}){
  const java=resolve(process.env.NB_TEST_JAVA);

  const child=spawn(java,['-Xmx192m','-XX:ActiveProcessorCount=2',
    '-jar',resolve('../backend',service,'target',service+'-0.0.1-SNAPSHOT.jar')],
    {env:{...env,...extra,SPRING_PROFILES_ACTIVE:profiles,SERVER_ADDRESS:'127.0.0.1',SERVER_PORT:new URL(origin).port,
      LOGGING_STRUCTURED_FORMAT_CONSOLE:'',LOGGING_PATTERN_CONSOLE:'%level %logger %msg %ex%n'},
      windowsHide:true,stdio:['ignore','pipe','pipe']});
  children.push(child);
  for(const stream of [child.stdout,child.stderr]){
    stream.on('data',data=>{
      for (const match of data.toString().matchAll(/(?:org\.springframework|org\.postgresql|java\.lang|org\.flowable)[\w.]+Exception\b/g)) {
        console.log('ERROR',service,match[0]);
      }
      for(const match of data.toString().matchAll(/Caused by: ([\w.$]+)(?:: ([^\r\n]+))?/g)){
        console.log(service,match[1],match[2]?.match(/(?:bean with name|class|parameter) ['\w.]+/)?.[0]??'');
      }
    });
  }
  await ready(origin+'/actuator/health',child);
  console.log(service,'ready');
}
function check(value,label){if(!value) throw Error(label);}
const origin='http://127.0.0.1:'+await port();
env.CUSTOMER_ORIGIN=origin;
env.EMPLOYEE_ORIGIN='http://127.0.0.1:'+await port();
env.EMPLOYEE_STATIC=pathToFileURL(resolve('../frontend/dist/employee-portal/browser')).href+'/';
env.CUSTOMER_SERVICE_URL='http://127.0.0.1:'+await port();
env.CORE_SERVICE_URL='http://127.0.0.1:'+await port();
env.CUSTOMER_STATIC=pathToFileURL(resolve('../frontend/dist/customer-portal/browser')).href+'/';
writeFileSync(fixture,JSON.stringify(realm),{flag:'wx'});
try {
  writeFileSync(staffFile,JSON.stringify(staffRealm),{flag:'wx'});
  compose('up','-d','--no-deps','redis','mailpit','keycloak');
  const kc='http://'+compose('port','keycloak','8080');
  env.EMPLOYEE_ISSUER=kc+'/realms/employees';
  env.CUSTOMER_ISSUER=kc+'/realms/customers';
  env.REDIS_PORT=compose('port','redis','6379').split(':').at(-1);
  env.MAILPIT_SMTP_PORT=compose('port','mailpit','1025').split(':').at(-1);
  env.MAILPIT_HOST='127.0.0.1';
  const mail='http://'+compose('port','mailpit','8025');
  await ready(env.CUSTOMER_ISSUER+'/.well-known/openid-configuration');
  console.log('Customer realm ready');
  await boot('customer-service',env.CUSTOMER_SERVICE_URL);
  await boot('core-banking-service',env.CORE_SERVICE_URL,'identity,employee',{
    CUSTOMER_JWKS:env.CUSTOMER_ISSUER+'/protocol/openid-connect/certs',
    SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWKSETURI:env.EMPLOYEE_ISSUER+'/protocol/openid-connect/certs'
  });
  await boot('api-gateway',origin);
  const sql = statement => compose('exec','-T','postgres','psql','-U','nexusbank','-d','nexusbank_customer','-v','ON_ERROR_STOP=1','-c',statement);
  const owner=crypto.randomUUID(), customer=crypto.randomUUID();
  sql("INSERT INTO onboarding.applicants VALUES ('"+owner+"'); INSERT INTO customer.customers VALUES ('"+customer+"','ACTIVE');"+
    "INSERT INTO customer.customer_identities(id,applicant_id,customer_id,identity_issuer,identity_subject,digital_banking_status) VALUES "+
    "('"+crypto.randomUUID()+"','"+owner+"',NULL,'"+env.CUSTOMER_ISSUER+"','"+identities[0].id+"','NOT_ACTIVATED'),"+
    "('"+crypto.randomUUID()+"',NULL,'"+customer+"','"+env.CUSTOMER_ISSUER+"','"+identities[1].id+"','ACTIVE');");
  if (process.env.NB_BROWSER!=='only') {
    for(const user of identities) {
      journey = user===identities[0] ? 'applicant' : 'registered customer';
      stage = 'anonymous session';
      try {
        await exercise(user,kc,mail,sql,customer);
      } catch (error) {
        if (process.env.NB_BROWSER !== 'both' || stage !== 'recovery replay') throw error;
        console.error('Recovery check failed:', error.message.startsWith('replacement enrollment required')
          ? error.message : 'unexpected recovery response');
        process.exitCode = 1;
      }
    }
  }
  if (process.env.NB_BROWSER) {
    journey='browser';
    stage='employee gateway';
    await boot('api-gateway',env.EMPLOYEE_ORIGIN,'employee');
    compose('exec','-T','postgres','psql','-U','nexusbank','-d','nexusbank_core','-v','ON_ERROR_STOP=1','-c',
      "INSERT INTO organization.employees(id,email,role_code,approval_id) VALUES ('"+staffId+"','"+staff.email+"','OM',gen_random_uuid());"+
      "INSERT INTO organization.employee_identities(id,employee_id,identity_issuer,identity_subject,activation_status) VALUES "+
      "(gen_random_uuid(),'"+staffId+"','"+env.EMPLOYEE_ISSUER+"','"+staff.id+"','INVITATION_PENDING');"+
      "INSERT INTO organization.employee_invitations(id,identity_id,purpose,status,provider_reference) "+
      "SELECT gen_random_uuid(),id,'ACTIVATION','PENDING',identity_subject FROM organization.employee_identities WHERE employee_id='"+staffId+"';");
    const { browserChecks } = await import('../../frontend/portal-smoke.mjs');
    await browserChecks({origin,employee:env.EMPLOYEE_ORIGIN,staff,code:()=>appCode(secret),mail,
      applicant:identities[0],stage:value=>{stage=value;}});
    const consumed = compose('exec','-T','postgres','psql','-U','nexusbank','-d','nexusbank_core','-At','-c',
      "SELECT count(*) FROM organization.employee_invitations WHERE provider_reference='"+staff.id+"' AND status='CONSUMED'");
    check(consumed==='1','expected one consumed activation');
    console.log('Staff activation consumed once');
  }
} catch(error) {
  console.error('Identity check failed at', journey, stage);
  console.error('Identity check failed:',error.code||error.status||error.message.split('\n')[0].replace(/https?:\S+/g,'[url]').slice(0,100));
  const logs=compose('logs','--tail','400','keycloak');
  const types = new Set(logs.match(/(?:org\.keycloak|java|jakarta|org\.postgresql|tech\.harishr)\.[\w.$]+(?:Exception|Error)\b/g));
  for (const type of types) console.error('Provider error class',type);
  for(const frame of [...new Set(logs.match(/(?:org\.keycloak\.authentication|tech\.harishr\.identity)\.[\w.$]+\([\w.]+:\d+\)/g))].slice(-10)) console.error('Provider frame',frame);
  for (const line of logs.split('\n').filter(v => v.includes('ExecutionExceptionHandler') && v.includes('ERROR: ')).slice(-6)) {
    const diagnostic = line.split('ERROR: ').at(-1).split(' at [Source:')[0];
    const unknownField = diagnostic.match(/Unrecognized field "([A-Za-z0-9_]+)"/);
    if (/^invalidPassword[A-Za-z]+Message$/.test(diagnostic)) console.error('Provider policy',diagnostic);
    else if (unknownField) console.error('Provider startup: unrecognized realm field', unknownField[1]);
    else if (!/secret|token|code=|credential=|session_id|password=|\{/.test(diagnostic.toLowerCase())) {
      console.error('Provider startup:', diagnostic.replace(/[A-Za-z0-9_-]{24,}/g, '[redacted]').slice(0,180));
    }
  }
  for(const match of logs.matchAll(/error="([a-z_]+)"/g)) console.error('Event',match[1]);
  for(const match of logs.matchAll(/(?:ERROR|WARN).*?([a-zA-Z.]+Exception|[a-zA-Z.]+Error|[A-Z_]{6,})/g)) console.error(match[1]);
  for(const line of logs.split('\n').filter(v=>/Caused by:|ERROR.*(Failed|Unexpected)|ERROR.*KC-SERVICES/.test(v)&&!/password|credentials|secret|token|code=|session_id|login_error/i.test(v)).slice(-5)) console.error(line.slice(0,160));
  process.exitCode=1;
} finally {
  for(const child of children) if(child.exitCode===null)child.kill();
  try {compose('rm','-s','-f','-v','keycloak','redis','mailpit');} finally {unlinkSync(fixture); unlinkSync(staffFile);}
}

async function exercise(user,kc,mail,sql,customerId){
  const jar=new Map();
  async function request(path,body,headers={},method=body?'POST':'GET'){
    let url=new URL(path,origin);
    for(let i=0;i<10;i++){
      check([origin,kc].includes(url.origin),'unexpected destination');
      const cookies=jar.get(url.origin)??new Map();
      jar.set(url.origin,cookies);
      const reply=await fetch(url,{redirect:'manual',method,body,
        headers:{...(body?{Origin:url.origin}:{}),...headers,cookie:[...cookies].map(pair=>pair.join('=')).join('; ')}});
      for(const item of reply.headers.getSetCookie()){
        const pair=item.split(';')[0], pos=pair.indexOf('=');
        cookies.set(pair.slice(0,pos),pair.slice(pos+1));
        if(pair.startsWith('NB_CUSTOMER='))check(/httponly/i.test(item),'session cookie flags');
      }
      const text=await reply.text();
      if(reply.status>=400 && url.origin===kc)console.error('Hosted page',url.pathname,reply.status,[...cookies.keys()].join(','),text.match(/Cookie not found|Invalid username or password|Invalid email or password|Unexpected error|Page expired|invalid code|Something went wrong|Invalid parameter/gi));
      if(![302,303,301].includes(reply.status)) return {status:reply.status,text};
      url=new URL(reply.headers.get('location'),url);
      body=undefined;
      method='GET';
    }
    throw Error('redirect limit');
  }
  function action(page){
    const link=page.text.match(/<form[^>]+action="([^"]+)"/i)?.[1];
    check(link,'missing form '+page.status);
    return link.replaceAll('&amp;','&');
  }
  check((await request('/api/v1/me')).status===401,'anonymous session');
  stage = 'login';
  const login=await request('/');
  check(login.text.includes('NexusBank'),'branded password page '+login.status);
  const passwordPage=await request(action(login),new URLSearchParams({username:user.email,password:user.credentials[0].value}));
  check(passwordPage.text.includes('Six-digit'),'email challenge '+passwordPage.status);
  check((await request('/api/v1/me')).status===401,'session before OTP');
  stage = 'email delivery';
  let message;
  for (let attempt=0; attempt<20 && !message; attempt++) {
    if (attempt) await sleep(250);
    const messages=await (await fetch(mail+'/api/v1/messages',{signal:AbortSignal.timeout(2000)})).json();
    message=messages.messages.find(m=>m.To.some(recipient=>recipient.Address===user.email));
  }
  check(message,'mail delivery');
  const code=(await (await fetch(mail+'/api/v1/message/'+message.ID)).json()).Text.match(/\b\d{6}\b/)?.[0];
  check(code,'expected six digits');
  stage = 'invalid email challenge';
  const wrong=await request(action(passwordPage),new URLSearchParams({code:code==='000000'?'111111':'000000'}));
  check(wrong.text.includes('Invalid or expired'),'wrong code rejection');
  const customer=user===identities[1];
  const submit=(form,fields)=>request(action(form),new URLSearchParams(fields));
  stage = 'email verification';
  let page=await submit(wrong,customer?{code,enroll:'yes'}:{code});
  check(page.status===200,'MFA challenge callback '+page.status);
  let codes;
  if(customer){
    stage = 'authenticator enrollment';
    const invalid=await submit(page,{totpSecret:input(page,'totpSecret'),totp:'invalid',userLabel:'Test'});
    check(invalid.text.includes('totpSecret'),'invalid enrollment accepted');
    check((await request('/api/v1/me')).status===401,'session before enrollment');
    stage = 'authenticator confirmation';
    const totpSecret=input(invalid,'totpSecret');
    const setup=await submit(invalid,{totpSecret,totp:appCode(totpSecret),userLabel:'Test'});
    stage = 'recovery enrollment';
    const generatedRecoveryAuthnCodes=input(setup,'generatedRecoveryAuthnCodes');
    codes=generatedRecoveryAuthnCodes.split(',');
    check(codes.length===10 && new Set(codes).size===10,'recovery set size');
    stage = 'recovery confirmation';
    page=await submit(setup,{generatedRecoveryAuthnCodes,generatedAt:input(setup,'generatedAt'),
      userLabel:'Test recovery',confirm:'on'});
  }
  stage = 'portal callback';
  check(page.status===200 && page.text.includes('app-root'),'portal callback '+page.status);
  stage = 'access lookup';
  const me=await request('/api/v1/me');
  check(me.status===200,'session status '+me.status);
  const applicant=user===identities[0];
  check(JSON.parse(me.text).identityCategory===(applicant?'APPLICANT':'CUSTOMER'),'category');
  check(!/access_token|refresh_token|id_token/i.test(me.text),'token exposure');
  const dashboard=await request('/api/v1/banking-dashboard');
  check(dashboard.status===(applicant?403:200),'dashboard authorization '+dashboard.status);
  const sessions='/api/v1/me/sessions';
  const entries=JSON.parse((await request(sessions)).text);
  const current=entries.find(item=>item.current);
  const cookie=jar.get(origin).get('NB_CUSTOMER');
  check(cookie && current && current.reference!==cookie,'opaque session handle');
  const otherTab=()=>fetch(origin+'/api/v1/me',{headers:{cookie:'NB_CUSTOMER='+cookie}});
  check((await otherTab()).status===200,'shared tab access');
  const csrfHeader={'X-XSRF-TOKEN':jar.get(origin).get('XSRF-TOKEN'),Origin:origin};
  stage = 'payment verification';
  const payment=(suffix,body)=>request('/api/v1/transaction-challenges'+suffix,
    JSON.stringify(body),{...csrfHeader,'Content-Type':'application/json'});
  if(applicant){
    check((await payment('',{operationId:crypto.randomUUID(),action:'TRANSFER'})).status===403,
      'applicant payment denial');
  } else {
    await verifyInstruction(payment,customerId,mail,user.email);
  }
  stage = 'session revocation';
  const revoke=ref=>request(sessions+'/'+ref,undefined,csrfHeader,'DELETE');
  const testRef=crypto.randomUUID(), foreignRef=crypto.randomUUID();
  const otherUser=identities.find(person=>person.id!==user.id);
  sql("INSERT INTO customer.portal_sessions(reference,issuer,subject,provider_session) VALUES "+
    "('"+testRef+"','"+env.CUSTOMER_ISSUER+"','"+user.id+"','"+crypto.randomUUID()+"'),"+
    "('"+foreignRef+"','"+env.CUSTOMER_ISSUER+"','"+otherUser.id+"','"+crypto.randomUUID()+"')");
  const history=JSON.parse((await request('/api/v1/me/login-history')).text);
  check(history.denials.length>0 && history.denials.every(value=>Number.isFinite(Date.parse(value))),
    'denied challenge history');
  check(!JSON.stringify(history).includes(user.email),'history excludes submitted identifiers');
  check(history.items.some(item=>item.reference===current.reference) &&
    !history.items.some(item=>item.reference===foreignRef),'history isolation');
  check((await revoke(foreignRef)).status===404,'foreign session rejection');
  check((await revoke(testRef)).status===204,'remote revocation');
  check((await revoke(testRef)).status===404,'revocation replay');
  check((await otherTab()).status===200,'remote revocation preserves current session');
  if(applicant){
    check((await revoke(current.reference)).status===204,'current revocation');
    check((await otherTab()).status===401,'revoked tab cannot recreate session');
    check((await request(sessions+'/status')).status===401,'passive revocation signal');
  }
  if(!applicant){
    sql("UPDATE customer.customer_identities SET digital_banking_status='SUSPENDED' WHERE customer_id IS NOT NULL");
    check((await request('/api/v1/me')).status===403,'suspension');
  }
  check((await request('/auth/logout',new URLSearchParams())).status===403,'CSRF rejection');
  const csrf=jar.get(origin).get('XSRF-TOKEN');
  check(csrf,'csrf cookie');
  const logout=await request('/auth/logout',new URLSearchParams(),{'X-XSRF-TOKEN':csrf});
  check(logout.status===204,'logout '+logout.status);
  check((await otherTab()).status===401,'old cookie rejected after logout');
  check((await request('/api/v1/me')).status===401,'logout invalidation');
  if(customer){
    stage = 'recovery replay';
    async function restart(){
      jar.clear();
      const prompt=await submit(await request('/auth/login'),{
        username:user.email,password:user.credentials[0].value
      });
      check(prompt.text.includes('value="recover"'),'missing recovery choice');
      return prompt;
    }
    const rejected=await submit(await restart(),{code:'invalid',change:'email'});
    check(rejected.text.includes('Invalid authenticator code'),'unverified preference change');
    const recovery=await submit(rejected,{change:'recover'});
    // This journey checks recovery consumption, independently of the realm's rapid-login lockout.
    await sleep(realm.quickLoginCheckMilliSeconds + 250);
    const invalid=await submit(recovery,{recoveryCodeInput:'invalid'});
    check(invalid.text.includes('recoveryCodeInput'),'invalid recovery accepted');
    await sleep(realm.quickLoginCheckMilliSeconds + 250);
    const replacement=await submit(invalid,{recoveryCodeInput:codes[0]});
    check(replacement.text.includes('totpSecret'),'replacement enrollment required, HTTP '+replacement.status+
      ', form '+['recoveryCodeInput','generatedRecoveryAuthnCodes','username','password'].filter(name=>
        replacement.text.includes('name="'+name+'"')).join(','));
    // Abandon setup to check consumption before a new set can invalidate the old one.
    const retry=await submit(await restart(),{change:'recover'});
    const replay=await submit(retry,{recoveryCodeInput:codes[0]});
    check(replay.text.includes('recoveryCodeInput'),'recovery replay accepted');
    check((await request('/api/v1/me')).status===401,'session after replay');
  }
  console.log(user.lastName,'password, email challenge, authorization and logout passed');
}

async function verifyInstruction(post,customer,mail,email){
  const sql=statement=>compose('exec','-T','postgres','psql','-U','nexusbank','-d','nexusbank_core',
    '-v','ON_ERROR_STOP=1','-At','-c',statement);
  const operationId=crypto.randomUUID();
  const action='TRANSFER';
  sql("INSERT INTO payments.pending_instructions(id,customer_id,action,source_account,amount,destination) "+
    "VALUES ('"+operationId+"','"+customer+"','TRANSFER','"+crypto.randomUUID()+"',100.00,'TEST1234')");
  async function issue(){
    const result=await post('',{operationId,action});
    check(result.status===201,'payment code issue '+result.status);
    const receipt=JSON.parse(result.text);
    check(!('code' in receipt) && receipt.operationId===operationId,'safe challenge response');
    const messages=await (await fetch(mail+'/api/v1/messages')).json();
    const delivery=messages.messages.find(m=>m.Subject==='NexusBank payment verification' &&
      m.To[0].Address===email);
    check(delivery,'payment mail');
    const text=(await (await fetch(mail+'/api/v1/message/'+delivery.ID)).json()).Text;
    const code=text.match(/Code ([0-9]{6})/)?.[1];
    check(code,'payment code format');
    return {id:receipt.challengeId,code};
  }
  const first=await issue();
  check((await post('/'+first.id+'/resend',{})).status===429,'resend cooldown');
  const verify=({id,code})=>post('/'+id+'/verify',{code});
  sql("UPDATE payments.pending_instructions SET amount=101 WHERE id='"+operationId+"'");
  check((await verify(first)).status===409,'changed amount');
  sql("UPDATE payments.pending_instructions SET amount=100,destination='TEST5678' WHERE id='"+operationId+"'");
  check((await verify(first)).status===409,'changed destination');
  sql("UPDATE payments.pending_instructions SET destination='TEST1234' WHERE id='"+operationId+"'");
  check((await verify(first)).status===409,'reverted instruction');
  await sleep(31000);
  const fresh=await issue();
  const wrong=await verify({...fresh,code:fresh.code==='000000'?'111111':'000000'});
  check(wrong.status===200 && JSON.parse(wrong.text).attemptsRemaining===4,'wrong transaction code');
  const results=await Promise.all([verify(fresh),verify(fresh)]);
  check(results.filter(r=>r.status===200 && JSON.parse(r.text).verified).length===1 &&
    results.some(r=>r.status===409),'concurrent payment verification');
  check(sql("SELECT count(*) FROM payments.transaction_challenges WHERE operation_id='"+operationId+
    "' AND verified_at IS NOT NULL AND consumed_at IS NULL")==='1','single pending authorization');
}

function input(page,name){
  const tag=page.text.match(/<input\b[^>]*>/gi)?.find(t=>t.includes('name="'+name+'"'));
  const value=tag?.match(/value="([^"]+)"/)?.[1];
  check(value,'missing hosted field '+name);
  return value;
}

// Keycloak posts the raw setup secret. Keep it in memory for this disposable realm.
function appCode(secret){
  const counter=Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(Math.floor(Date.now()/30000)));
  const digest=createHmac('sha1',secret).update(counter).digest();
  const value=digest.readUInt32BE(digest.at(-1)&15)&0x7fffffff;
  return String(value%1000000).padStart(6,'0');
}
