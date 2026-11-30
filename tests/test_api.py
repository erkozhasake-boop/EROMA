import subprocess,tempfile,urllib.request,urllib.parse,urllib.error,http.cookiejar,time,json,os
root=str(__import__("pathlib").Path(__file__).resolve().parents[1]); td=tempfile.mkdtemp(); jar=root+'/Darihana.jar'
def start():
 p=subprocess.Popen(['java','-Ddata.dir='+td,'-Dport=8091','-jar',jar],stdout=subprocess.PIPE,stderr=subprocess.PIPE)
 for i in range(100):
  try: urllib.request.urlopen('http://127.0.0.1:8091/api/session');return p
  except:time.sleep(.1)
 raise Exception(p.stderr.read().decode())
cj=http.cookiejar.CookieJar();client=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
def req(path,data=None,expected=200):
 r=urllib.request.Request('http://127.0.0.1:8091/api/'+path,data=urllib.parse.urlencode(data).encode() if data is not None else None,headers={'X-Darihana':'1'})
 try:res=client.open(r)
 except urllib.error.HTTPError as e:res=e
 assert res.code==expected,(path,res.code,res.read());return json.load(res)
p=start()
try:
 req('data',expected=401);req('setup',{'user':'admin','password':'TestPassword123'});req('setup',{'user':'x','password':'12345678'},400)
 assert len(req('data')['medicines'])==9
 for m in req('data')['medicines']:
  assert m['stock']=='0' and m['image'].startswith('/assets/')
  response=client.open('http://127.0.0.1:8091'+m['image']);assert response.code==200 and response.headers['Content-Type']=='image/png'
 req('medicine',{'name':'Тест <script>','category':'Тест','maker':'Santo','price':850,'cost':500,'stock':10});mid=req('data')['medicines'][-1]['id'];date=__import__('datetime').datetime.now(__import__('zoneinfo').ZoneInfo('Asia/Almaty')).date().isoformat()
 req('sale',{'id':mid,'qty':2,'date':date});req('expense',{'name':'Доставка','category':'Доставка','amount':200,'date':date});req('sale',{'id':mid,'qty':99,'date':date},400)
 d=req('data');assert d['medicines'][-1]['stock']=='8';assert sum(int(x['revenue'])-int(x['cost']) for x in d['sales'])-sum(int(x['amount']) for x in d['expenses'])==500
 req('purchase',{'id':mid,'qty':2,'cost':800,'date':date});d=req('data');assert d['medicines'][-1]['stock']=='10' and d['medicines'][-1]['cost']=='560'
 req('sale',{'id':mid,'qty':-1,'date':date},400);req('sale',{'id':mid,'qty':1,'date':'2099-01-01'},400)
 image='data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII='
 req('medicine',{'id':mid,'name':'Фото тест','category':'Test','maker':'Test','price':850,'cost':560,'image':image});assert req('data')['medicines'][-1]['image']==image
 req('medicine',{'id':mid,'name':'Фото тест','category':'Test','maker':'Test','price':850,'cost':560,'image':'data:image/png;base64,AAA='},400)
 d=req('data')
 req('logout',{});req('data',expected=401);req('login',{'user':'admin','password':'wrong'},401);req('login',{'user':'admin','password':'TestPassword123'})
 p.terminate();p.wait();p=start();req('data',expected=401);req('login',{'user':'admin','password':'TestPassword123'});assert req('data')==d
 req('password',{'old':'wrong','password':'NewPassword123'},400);req('password',{'old':'TestPassword123','password':'NewPassword123'});req('data',expected=401);req('login',{'user':'admin','password':'NewPassword123'})
 assert len(req('data')['medicines'])==10
 print('PASS: Kazakh catalog, 9 images, no duplicates after restart; authentication, validation, overselling, profit=500, weighted cost=560, persistence after restart, password change')
finally:p.terminate();p.wait()
