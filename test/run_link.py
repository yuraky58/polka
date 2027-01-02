"""Page tests of 7.4: the connection comes back by itself, a jump from outside asks first."""
src=open('test/run_new.py',encoding='utf-8').read(); exec(compile(src[:src.index('def go(pg')],'run_new.py','exec'))
import time
SSHN=[0]; NETW=[""]; real10=handle
def handle(page,m,a):
    if m=="link": return NETW[0]
    if m=="ssh":
        SSHN[0]+=1
        if OFF[0]: raise Exception("timeout")
        return {}
    if m in("ttyIn","ttySize","sshEnd","ttyAck"): return None
    return real10(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    login(pg); E=pg.evaluate; off=lambda:pg.get_by_text("NAS не отвечает"); link=lambda:pg.locator("#link"); word=lambda:link().inner_text() if link().count() else ""
    def gone(): OFF[0]=True; st["noset"]=True
    def here(): OFF[0]=False; st["noset"]=False; return time.time()
    pg.locator(".top").first.wait_for(); E("theme()")
    # NAS
    gone(); E("nasLoad()"); off().first.wait_for(timeout=4000); until(pg,lambda:"подключаюсь" in word(),4000); ck("Нет связи с NAS" in word(),"the page says it is reconnecting"); shot("l1"); n=len(PINGS); W(2500); ck(1<=len(PINGS)-n<=3,f"it keeps asking, not too often {len(PINGS)-n}")
    t=here(); until(pg,lambda:off().count()==0,8000); d=time.time()-t; ck(off().count()==0 and d<6.5,f"NAS page is back by itself, {d:.1f} s"); until(pg,lambda:link().count()==0,4000); ck(link().count()==0,"the sign goes away")
    # files, photos, notes, a page over them
    for name,js in (("files","tab('files');void go('/Документы')"),("photos","tab('photos');photosReload()"),("notes","tab('notes');Q.list=null;Q.busy=false;notesLoad()"),("a settings page","tab('nas');dockPage()")):
        W(200); gone(); E(js); until(pg,lambda:link().count()==1,6000); bad=pg.get_by_role("button",name="Повторить"); until(pg,lambda:bad.count()>0,3000); had=bad.count(); t=here(); until(pg,lambda:bad.count()==0 and link().count()==0,12000); d=time.time()-t; ck(had>0 and bad.count()==0 and d<10,f"{name}: back without a tap, {d:.1f} s")
        if name=="a settings page": back()
    # the phone has no network at all, then it has
    E("EV.net(false)"); until(pg,lambda:"Нет сети" in word(),3000) ; ck("Нет сети" in word() or link().count()==0,"no network: "+word()); E("EV.net(true)"); until(pg,lambda:link().count()==0,4000); ck(link().count()==0,"network is back")
    # sign-in page of somebody's Wi-Fi, a NAS that is starting; a refused password is another matter
    ck(E("['cert:AA','redirect:http://x','notdsm','busy','tls','auth:105','quick:none'].every(comes)&&!['auth:400','auth:407','dsm:105','quick:noid','lock'].some(comes)&&denied('auth:400')&&!denied('auth:119')"),"what is worth another try and what is not")
    # terminal
    E("void openTerminal()"); until(pg,lambda:E("T.on"),5000); k=SSHN[0]; gone(); E("ttyEnd('net')"); W(1500); ck("подключаемся снова" in pg.locator(".tnote").inner_text() or SSHN[0]>k,"terminal says so"); here(); until(pg,lambda:E("T.on"),12000); ck(E("T.on") and SSHN[0]>k,"terminal signs in again by itself"); E("ttyEnd('')"); k=SSHN[0]; W(4500); ck(SSHN[0]==k,"but not after exit"); back()
    # another app cannot run a command
    E("mem.set('cmds:'+S.cur,[{id:'a1',n:'Стереть',c:'sudo reboot',ask:false}])")
    E("window.RAN=0;runCmd=async()=>{RAN++;return {code:0,out:''}};0"); E("void jump({k:'cmd',p:'a1',ask:true})"); until(pg,lambda:"Выполнить" in pg.locator(".sh").last.inner_text(),2000); ck(E("RAN")==0 and "sudo reboot" in pg.locator(".sh").last.inner_text(),"a jump from outside shows the command and asks"); back(); W(200); E("void jump({k:'cmd',p:'a1'})"); until(pg,lambda:E("RAN")==1,2000); ck(E("RAN")==1,"our own shortcut runs at once")
    ck(E("[level('background_scrubbing'),level('data_scrubbing'),level('background_crashed'),level('something_new'),stateName('background_scrubbing')].join()")=="ok,ok,bad,soso,Проверка данных","work of DSM in the background is not a trouble")
    E("window.STW=N.st;N.st=JSON.parse(JSON.stringify(N.st));{const v=N.st.volumes;v[0].status='background_scrubbing';v[0].progress={percent:'37.4',step:'x'}};1"); ck(E("stoIll().filter(x=>x.t.startsWith('Том 1')).length")==0 and "Проверка данных, 37 %" in E("h('div',null,volBlock(N.st.volumes[0],0,'')).innerText||h('div',null,volBlock(N.st.volumes[0],0,'')).textContent"),"planned work with its share, no warning"); ck(E("N.st.volumes[0].status='crashed',lvCls(stoIll().find(x=>x.t.startsWith('Том 1')).lv)")=="alarm" and E("N.st.volumes[0].status='very_new',(x=>[lvCls(x.lv),x.t].join())(stoIll().find(x=>x.t.startsWith('Том 1')))").startswith("amber,Том 1: Незнакомое состояние: very new"),"red for a failure, yellow for the unknown"); E("N.st=STW;1")
    # why it keeps silent, as far as the phone can tell
    card=lambda:pg.locator(".off").first; E("window.WASL=JSON.stringify(S.list);tab('nas');{const p=S.list.find(x=>x.id===S.cur);p.url='https://192.168.1.5:5001';p.macs=['aa:bb:cc:dd:ee:ff']};1"); gone()
    for v,w,wake in (("cell","NAS в домашней сети",0),("none","Телефон не в сети",0),("","NAS не отвечает",1)):
        NETW[0]=v; E("NETW.at=0;void nasLoad()"); until(pg,lambda:card().count() and w in card().inner_text(),6000); x=card().inner_text() if card().count() else ""; ck(w in x and x.count("Разбудить")==wake,f"{v or 'wi-fi'}: "+x.replace("\n"," | ")); shot("l2"+v)
    NETW[0]="cell"; E("S.list.find(x=>x.id===S.cur).url='https://nas.example.org:5001';NETW.at=0;void nasLoad()"); W(1500); ck("NAS не отвечает" in card().inner_text(),"an address of the internet is another matter"); ck(E("['http://10.0.0.2:5000','pve://192.168.1.9:8006','sftp://nas','https://diskstation.local:5001','https://[fe80::1]:5001'].every(homeOnly)&&!['https://x.quickconnect.to','https://8.8.8.8:5001','pve://pve.example.org:8006'].some(homeOnly)"),"which addresses are of a home"); w=E("[document.querySelector('.off').getBoundingClientRect().left,(document.querySelector('.dash .card2')||document.querySelector('.off')).getBoundingClientRect().left]"); ck(w[0]==w[1],"both cards in one line %s"%w); E("S.list=JSON.parse(WASL);1"); NETW[0]=""; here()
    ck(not errs,f"no script errors {errs[:3]}")
main(go)
