import { spawn, execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync, unlinkSync } from 'node:fs';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { createServer } from 'node:net';
import { setTimeout as sleep } from 'node:timers/promises';

const project = process.argv[2];
if (!/^nb-test-[a-f0-9]{32}$/.test(project)) throw Error('Disposable project required');
process.chdir(resolve(import.meta.dirname, '..'));
const children = [];
const fixture = resolve('../backend/keycloak/providers/email-otp/target', project+'.json');
const identities = ['applicant','customer'].map(name => ({
  id:crypto.randomUUID(), username:name+'@example.invalid', email:name+'@example.invalid',
  firstName:'Sample',lastName:name,emailVerified:true,enabled:true,
  credentials:[{type:'password',temporary:false,value:crypto.randomUUID()}]
}));
const realm = JSON.parse(readFileSync('../backend/keycloak/realms/customers-realm.json'));
realm.users = identities;
const env = {...process.env, CUSTOMER_CLIENT_SECRET:crypto.randomUUID(), REALM_IMPORT:fixture};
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
async function boot(service,origin){
  const java=resolve(process.env.NB_TEST_JAVA);

  const child=spawn(java,['-Xmx192m','-XX:ActiveProcessorCount=2',
    '-jar',resolve('../backend',service,'target',service+'-0.0.1-SNAPSHOT.jar')],
    {env:{...env,SPRING_PROFILES_ACTIVE:'identity',SERVER_ADDRESS:'127.0.0.1',SERVER_PORT:new URL(origin).port,
      LOGGING_STRUCTURED_FORMAT_CONSOLE:'',LOGGING_PATTERN_CONSOLE:'%level %logger %msg %ex%n'},
      windowsHide:true,stdio:['ignore','pipe','pipe']});
  children.push(child);
  for(const stream of [child.stdout,child.stderr]){
    stream.on('data',data=>{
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
env.CUSTOMER_SERVICE_URL='http://127.0.0.1:'+await port();
env.CUSTOMER_STATIC=pathToFileURL(resolve('../frontend/dist/customer-portal/browser')).href+'/';
writeFileSync(fixture,JSON.stringify(realm),{flag:'wx'});
try {
  compose('up','-d','--no-deps','redis','mailpit','keycloak');
  const kc='http://'+compose('port','keycloak','8080');
  env.CUSTOMER_ISSUER=kc+'/realms/customers';
  env.REDIS_PORT=compose('port','redis','6379').split(':').at(-1);
  const mail='http://'+compose('port','mailpit','8025');
  await ready(env.CUSTOMER_ISSUER+'/.well-known/openid-configuration');
  console.log('Customer realm ready');
  await boot('customer-service',env.CUSTOMER_SERVICE_URL);
  await boot('api-gateway',origin);
  const sql = statement => compose('exec','-T','postgres','psql','-U','nexusbank','-d','nexusbank_customer','-v','ON_ERROR_STOP=1','-c',statement);
  const owner=crypto.randomUUID(), customer=crypto.randomUUID();
  sql("INSERT INTO onboarding.applicants VALUES ('"+owner+"'); INSERT INTO customer.customers VALUES ('"+customer+"','ACTIVE');"+
    "INSERT INTO customer.customer_identities(id,applicant_id,customer_id,identity_issuer,identity_subject,digital_banking_status) VALUES "+
    "('"+crypto.randomUUID()+"','"+owner+"',NULL,'"+env.CUSTOMER_ISSUER+"','"+identities[0].id+"','NOT_ACTIVATED'),"+
    "('"+crypto.randomUUID()+"',NULL,'"+customer+"','"+env.CUSTOMER_ISSUER+"','"+identities[1].id+"','ACTIVE');");
  for(const user of identities) {
    await exercise(user,kc,mail,sql);
  }
} catch(error) {
  console.error('Identity check failed:',error.code||error.status||error.message.split('\n')[0].replace(/https?:\S+/g,'[url]').slice(0,100));
  const logs=compose('logs','--tail','150','keycloak');
  for(const match of logs.matchAll(/error="([a-z_]+)"/g)) console.error('Event',match[1]);
  for(const match of logs.matchAll(/(?:ERROR|WARN).*?([a-zA-Z.]+Exception|[a-zA-Z.]+Error|[A-Z_]{6,})/g)) console.error(match[1]);
  for(const line of logs.split('\n').filter(v=>/Caused by:|ERROR.*(Failed|Unexpected)|ERROR.*KC-SERVICES/.test(v)&&!/password|credentials|secret|token|code=|session_id|login_error/i.test(v)).slice(-5)) console.error(line.slice(0,160));
  process.exitCode=1;
} finally {
  for(const child of children) if(child.exitCode===null)child.kill();
  try {compose('rm','-s','-f','-v','keycloak','redis','mailpit');} finally {unlinkSync(fixture);}
}

async function exercise(user,kc,mail,sql){
  const jar=new Map();
  async function request(path,body,headers={}){
    let url=new URL(path,origin);
    for(let i=0;i<10;i++){
      check([origin,kc].includes(url.origin),'unexpected destination');
      const cookies=jar.get(url.origin)??new Map();
      jar.set(url.origin,cookies);
      const reply=await fetch(url,{redirect:'manual',method:body?'POST':'GET',body,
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
    }
    throw Error('redirect limit');
  }
  function action(page){
    const link=page.text.match(/<form[^>]+action="([^"]+)"/i)?.[1];
    check(link,'missing form '+page.status);
    return link.replaceAll('&amp;','&');
  }
  check((await request('/api/v1/me')).status===401,'anonymous session');
  const login=await request('/auth/login');
  check(login.text.includes('NexusBank'),'branded password page '+login.status);
  const passwordPage=await request(action(login),new URLSearchParams({username:user.email,password:user.credentials[0].value}));
  check(passwordPage.text.includes('Six-digit'),'email challenge '+passwordPage.status);
  check((await request('/api/v1/me')).status===401,'session before OTP');
  const messages=await (await fetch(mail+'/api/v1/messages')).json();
  const message=messages.messages.find(m=>m.To[0].Address===user.email);
  check(message,'mail delivery');
  const code=(await (await fetch(mail+'/api/v1/message/'+message.ID)).json()).Text.match(/\b\d{6}\b/)?.[0];
  check(code,'expected six digits');
  const wrong=await request(action(passwordPage),new URLSearchParams({code:code==='000000'?'111111':'000000'}));
  check(wrong.text.includes('Invalid or expired'),'wrong code rejection');
  const page=await request(action(wrong),new URLSearchParams({code}));
  check(page.status===200 && page.text.includes('app-root'),'portal callback '+page.status);
  const me=await request('/api/v1/me');
  check(me.status===200,'session status '+me.status);
  const applicant=user===identities[0];
  check(JSON.parse(me.text).identityCategory===(applicant?'APPLICANT':'CUSTOMER'),'category');
  check(!/access_token|refresh_token|id_token/i.test(me.text),'token exposure');
  const dashboard=await request('/api/v1/banking-dashboard');
  check(dashboard.status===(applicant?403:200),'dashboard authorization '+dashboard.status);
  if(!applicant){
    sql("UPDATE customer.customer_identities SET digital_banking_status='SUSPENDED' WHERE customer_id IS NOT NULL");
    check((await request('/api/v1/me')).status===403,'suspension');
  }
  check((await request('/auth/logout',new URLSearchParams())).status===403,'CSRF rejection');
  const csrf=jar.get(origin).get('XSRF-TOKEN');
  check(csrf,'csrf cookie');
  const logout=await request('/auth/logout',new URLSearchParams(),{'X-XSRF-TOKEN':csrf});
  check(logout.status===204,'logout '+logout.status);
  check((await request('/api/v1/me')).status===401,'logout invalidation');
  console.log(user.lastName,'password, email challenge, authorization and logout passed');
}
