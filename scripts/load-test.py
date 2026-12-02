"""Concurrent HTTP workload against a disposable localhost instance. No benchmark claims."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import json
from time import perf_counter, sleep
from urllib.request import Request, urlopen
from uuid import uuid4

BASE='http://127.0.0.1:8080'

def get(path):
    with urlopen(BASE+path,timeout=10) as r:return json.load(r)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--orders',type=int,default=80)
    p.add_argument('--threads',type=int,default=12)
    a=p.parse_args()
    if not 1<=a.orders<=1000 or not 1<=a.threads<=32:p.error('1–1000 orders and 1–32 threads')
    prefix='load-'+uuid4().hex
    keys=[f'{prefix}-{i}' for i in range(a.orders)]
    requests=keys+keys[::2]
    def submit(key):
        start=perf_counter();req=Request(BASE+'/api/v1/orders',data=b'{"sku":"MAT-01","quantity":2}',headers={'Content-Type':'application/json','Idempotency-Key':key})
        with urlopen(req,timeout=30) as r:payload=json.load(r);code=r.status
        assert code in (200,202)
        return key,payload,1000*(perf_counter()-start)
    start=perf_counter()
    with ThreadPoolExecutor(max_workers=a.threads) as pool:results=list(pool.map(submit,requests))
    duration=perf_counter()-start
    ids={}
    for key,payload,_ in results:
        assert ids.setdefault(key,payload['id'])==payload['id']
    assert len(set(ids.values()))==a.orders
    assert sum(not p['replayed'] for _,p,_ in results)==a.orders
    pending=set(ids.values());counts={}
    deadline=perf_counter()+90
    while pending and perf_counter()<deadline:
        for ident in list(pending):
            state=get('/api/v1/orders/'+ident)['status']
            if state!='QUEUED':pending.remove(ident);counts[state]=counts.get(state,0)+1
        if pending:sleep(.25)
    assert not pending,'Orders did not reach terminal state within 90s'
    assert not counts.get('DEAD_LETTER',0),'Unexpected dead-letter outcome'
    assert all(r['consumed']==r['fulfilled'] for r in get('/api/v1/snapshot')['controls'])
    timings=sorted(t for _,_,t in results)
    def percentile(q):return round(timings[round((len(timings)-1)*q)],2)
    print(json.dumps({'requests':len(requests),'unique_orders':a.orders,'replays':len(requests)-a.orders,'terminal_outcomes':counts,'submission_duration_s':round(duration,3),'request_latency_ms':{'p50':percentile(.5),'p95':percentile(.95)},'note':'Single local run; not a production benchmark'},indent=2))
if __name__=='__main__':main()
