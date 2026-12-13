"""Real end-to-end checks; ONLY containers of Compose project pr8_mirea are stopped/restored."""
import os,json,time,uuid,base64,threading,subprocess,urllib.request,urllib.error
from pathlib import Path
ROOT=Path(__file__).resolve().parent
os.chdir(ROOT)
BASE=os.getenv('TEST_BASE_URL','http://127.0.0.1:8090');TOKEN='';checks=[]
def docker(*args):return subprocess.check_output(['docker','compose',*args],text=True,encoding='utf-8',stderr=subprocess.STDOUT).strip()
def req(method,path,body=None,expected=200,trace=None,token=None):
    bearer=TOKEN if token is None else token
    headers={'X-Request-ID':trace or 'verify-'+str(uuid.uuid4())}
    if bearer:headers['Authorization']='Bearer '+bearer
    if body is not None:headers['Content-Type']='application/json'
    request=urllib.request.Request(BASE+path,method=method,headers=headers,data=None if body is None else json.dumps(body).encode())
    start=time.monotonic()
    try:
        with urllib.request.urlopen(request,timeout=12) as response:code=response.status;raw=response.read()
    except urllib.error.HTTPError as error:code=error.code;raw=error.read()
    data=json.loads(raw) if raw else None
    if expected is not None:assert code==expected,(method,path,code,data)
    return code,data,round(time.monotonic()-start,3)
def token(scopes):
    basic=base64.b64encode(('pr8-demo:'+os.getenv('OAUTH_CLIENT_SECRET','local-practice-secret')).encode()).decode()
    request=urllib.request.Request(BASE+'/auth/oauth2/token',data=('grant_type=client_credentials&scope='+urllib.parse.quote(scopes)).encode(),headers={'Authorization':'Basic '+basic,'Content-Type':'application/x-www-form-urlencoded'})
    with urllib.request.urlopen(request,timeout=10) as response:return json.load(response)['access_token']
def wait(fn,timeout=100):
    end=time.monotonic()+timeout;last=None
    while time.monotonic()<end:
        try:
            value=fn()
            if value:return value
        except Exception as e:last=e
        time.sleep(2)
    raise AssertionError('Timed out: '+str(last))
def record(name,result):
    checks.append({'name':name,'result':result});print(name+': '+json.dumps(result,ensure_ascii=False),flush=True)
def healthy(service):
    ids=docker('ps','-q',service).splitlines()
    return ids and all(subprocess.check_output(['docker','inspect','--format','{{.State.Health.Status}}',i],text=True).strip()=='healthy' for i in ids)
def create(trace=None):return req('POST','/api/orders',{'productId':1,'quantity':2,'customer':'Sergey','address':'Moscow, Vernadsky 78'},201,trace)[1]
def delivery(order):
    code,data,_=req('GET','/api/deliveries/'+order['id'],expected=None)
    return data if code==200 else None
wait(lambda:req('GET','/actuator/health',token='')[0]==200)
TOKEN=wait(lambda:token('api orders.write operations'))
wait(lambda:req('GET','/api/suppliers/products')[1])
req('GET','/api/orders',expected=401,token='')
read_token=token('api')
req('POST','/api/orders',{'productId':1,'quantity':1,'customer':'test','address':'test'},expected=403,token=read_token)
record('OAuth2','JWT authentication 401; insufficient write scope 403; valid client_credentials token accepted')
trace='pr8-flow-'+str(uuid.uuid4());order=create(trace)
assert order['requestId']==trace and order['total']==170
record('Gateway -> Order -> Supplier (Feign)',order)
wait(lambda:delivery(order));record('RabbitMQ -> Delivery',delivery(order))
system=req('GET','/api/system')[1];assert len(system['configGitCommit'])==40;record('Git configuration and health',system)
registry=req('GET','/api/discovery')[1];record('Eureka registry',registry)
# SSE is read while separate HTTP requests make durable status changes.
events=[];errors=[];started=time.monotonic()
def updates():
    try:
        for status in ['ACCEPTED','IN_TRANSIT','DELIVERED']:
            time.sleep(1.2);req('PUT','/api/deliveries/'+order['id'],{'status':status},trace=trace)
    except Exception as e:errors.append(str(e))
sse=urllib.request.Request(BASE+'/api/deliveries/'+order['id']+'/events',headers={'Authorization':'Bearer '+TOKEN,'Accept':'text/event-stream','X-Request-ID':trace})
with urllib.request.urlopen(sse,timeout=12) as response:
    assert response.headers.get_content_type()=='text/event-stream'
    worker=threading.Thread(target=updates);worker.start()
    for raw in response:
        if raw.startswith(b'data:'):
            event=json.loads(raw[5:]);event['receivedSeconds']=round(time.monotonic()-started,3);events.append(event);print('SSE '+event['status']+' +'+str(event['receivedSeconds'])+' s',flush=True)
worker.join();assert not errors,errors
assert [e['status'] for e in events]==['CREATED','ACCEPTED','IN_TRANSIT','DELIVERED']
assert all(events[i]['receivedSeconds']-events[i-1]['receivedSeconds']>.6 for i in range(1,4)),events
record('Reactive SSE through Gateway',events)
req('PUT','/api/deliveries/'+order['id'],{'status':'ACCEPTED'},409)
# Re-deliver the same persisted event; no second delivery or CREATED event.
req('POST','/api/orders/'+order['id']+'/replay',expected=202)
def audit():
    rows=req('GET','/api/deliveries/audit?requestId='+trace)[1]
    return rows if any(r['outcome']=='DUPLICATE_IGNORED' for r in rows) else None
rows=wait(audit);all_deliveries=req('GET','/api/deliveries')[1]
assert sum(d['orderId']==order['id'] for d in all_deliveries)==1
record('Idempotent duplicate event',rows)
counts={}
for _ in range(16):
    d=delivery(order);counts[d['instanceId']]=counts.get(d['instanceId'],0)+1
assert len(counts)==2,counts;record('Load balancing: two Delivery instances',counts)
if os.getenv('SKIP_FAILURES')!='1':
    try:
        docker('stop','supplier-service');failed=[]
        for n in range(6):
            code,body,elapsed=req('POST','/api/orders',{'productId':1,'quantity':1,'customer':'failure probe','address':'test'},expected=503,trace='pr8-failure-'+str(n));assert elapsed<8;failed.append({'seconds':elapsed,'detail':body.get('detail')})
        circuit=req('GET','/api/orders/resilience')[1];assert circuit['supplierCircuit']=='OPEN';record('Supplier stopped: bounded 503 and OPEN circuit',{'calls':failed,'circuit':circuit})
    finally:docker('start','supplier-service');wait(lambda:healthy('supplier-service'),160)
    recovered=wait(lambda:create('pr8-recovery-'+str(uuid.uuid4())),100);create('pr8-half-open-second')
    assert req('GET','/api/orders/resilience')[1]['supplierCircuit']=='CLOSED';record('Supplier restored; circuit CLOSED',recovered)
    # Durable queue survives both consumers being offline.
    try:
        docker('stop','delivery-service');queued=create('pr8-queued-'+str(uuid.uuid4()))
        stats=wait(lambda:(s if (s:=req('GET','/api/broker')[1])['messagesReady']>=1 else None),45)
        record('Consumers stopped: event waits in durable RabbitMQ queue',stats)
    finally:docker('start','delivery-service');wait(lambda:healthy('delivery-service'),200)
    wait(lambda:delivery(queued));record('Consumers restored: queued order delivered',delivery(queued))
    # Order transaction survives a broker outage thanks to the outbox.
    try:
        docker('stop','rabbitmq');pending=create('pr8-outbox-'+str(uuid.uuid4()))
        outbox=req('GET','/api/orders/'+pending['id']+'/outbox')[1];assert outbox and outbox[0]['sent'] is False
        record('Broker stopped: committed order + pending outbox',outbox)
    finally:docker('start','rabbitmq');wait(lambda:healthy('rabbitmq'),160)
    wait(lambda:delivery(pending),100);record('Broker restored: outbox delivered without losing order',delivery(pending))
    # Database persistence: restart service, keeping its independent PostgreSQL volume.
    docker('restart','order-service');wait(lambda:healthy('order-service'),160)
    wait(lambda:req('GET','/api/orders/'+order['id'])[1]);record('Order survives service restart',order['id'])
record('RabbitMQ final',req('GET','/api/broker')[1])
if os.getenv('KUBERNETES')=='1':
    collected=[]
    for component in ['gateway','order-service','supplier-service','delivery-service']:
        names=subprocess.check_output(['kubectl','--context','pr8-mirea','-n','pr8-mirea','get','pods','-l','app='+component,'-o','jsonpath={.items[*].metadata.name}'],text=True).split()
        for name in names:
            text=subprocess.check_output(['kubectl','--context','pr8-mirea','-n','pr8-mirea','logs',name],text=True,encoding='utf-8')
            collected.extend(component+' | '+line for line in text.splitlines())
    logs='\n'.join(collected)
else:
    logs=docker('logs','--no-color','gateway','order-service','supplier-service','delivery-service')
trace_lines=[line for line in logs.splitlines() if trace in line]
assert any('supplier-service' in line for line in trace_lines) and any('order-service' in line for line in trace_lines) and any('delivery-service' in line for line in trace_lines) and any('gateway' in line for line in trace_lines),trace_lines
(ROOT/'logs').mkdir(exist_ok=True)
(ROOT/('logs/trace-k8s.txt' if os.getenv('KUBERNETES')=='1' else 'logs/trace.txt')).write_text('\n'.join(trace_lines),encoding='utf-8')
(ROOT/('logs/verification-k8s.json' if os.getenv('KUBERNETES')=='1' else 'logs/verification.json')).write_text(json.dumps({'status':'PASS','requestId':trace,'orderId':order['id'],'checks':checks},indent=2),encoding='utf-8')
print('ALL END-TO-END CHECKS PASSED',flush=True)
