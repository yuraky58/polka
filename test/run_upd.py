"""Page test of 8.27: ARC Control updates itself and may lose its own word on how it goes."""
src=open('test/run_six.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_six.py','exec'))
real=handle; U_=dict(mode="idle",ver="5.1.62-0",ctl=[],upd=0)
def handle(page,m,a):
    if m=="arc" and a["path"].startswith("autoUpdate"):
        if U_["mode"]=="away": raise Exception("noarc")
        if "action=update" in a["path"]: U_["mode"]="run"; U_["upd"]+=1
        run=U_["mode"]=="run"; return dict(success=True,settings={},running=run,installing="arc-control" if run else "",error="",packages=[dict(package="arc-control",dname="Arc Control",installed="5.1.62-0",available="5.1.63-0",update=True,compatible=True)])
    if m in("syno","dsm","api") or "api" in a:
        s=json.dumps(a)
        if "Core.Package.Control" in s: U_["ctl"].append(a.get("method")); U_["mode"]="idle"; return {}
        if '"SYNO.Core.Package"' in s or '"Core.Package"' in s: return dict(packages=[dict(id="arc-control",version=U_["ver"],additional=dict(status="running"))])
    return real(page,m,a)
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; t=lambda:pg.locator(".spage").last.inner_text(); u=lambda f,ms=7000:until(pg,f,ms); start=lambda:(pg.locator(".spage .row",has_text="Arc Control").click(),pg.locator(".sh .btn.go").click())
    login(pg); W(500); E("arcPkgs()"); u(lambda:"5.1.63" in t()); start(); ck(u(lambda:"Обновляем arc-control" in t()) and U_["upd"]==1 and "Дольше обычного" not in t(),"it goes on, nothing to worry about")
    U_["mode"]="away"; ck(u(lambda:"перезапускается" in t()),"it does not answer: said so"); U_["mode"]="run"; U_["ver"]="5.1.63-0"; ck(u(lambda:"обновлён до 5.1.63-0" in t()) and "Обновляем" not in t() and "Последняя" in t(),"DSM has the new version: done, whatever ARC Control says"); shot("upd1"); back()
    U_.update(ver="5.1.62-0",mode="run"); E("mem.set(updKey(),Date.now()-5*60000);arcPkgs()"); ck(u(lambda:"Дольше обычного" in t()) and ", 5 мин" in t(),"stuck: said how long"); shot("upd2")
    pg.locator(".spage .btn",has_text="Перезапустить").click(); pg.locator(".sh .btn").last.click() if pg.locator(".sh .btn.go").count()==0 else pg.locator(".sh .btn.go").click(); ck(u(lambda:U_["ctl"]==["stop","start"]),"the package is restarted: %s"%U_["ctl"]); ck(u(lambda:"Обновляем" not in t() and "Обновить" in t()) and E("mem.get(updKey(),null)") is None,"and can be updated again");
    # through the Package Center: the catalogue comes slowly, the taps are impatient
    E("mem.set(updKey(),null);closeAll();PG.step=250"); U_.update(mode="idle",ver="5.1.62-0"); E("""window.asked_=0;window.hubAll0=hubAll;window.hubAll=async f=>{asked_++;await wait(900);PG.all=[{id:'arc-control',name:'Arc Control',ver:'5.1.63-0',need:[],bad:[],other:true,link:'https://x/a.spk',qu:true,size:1,by:'',desc:'',log:'New'}];return PG.all};window.hubOwn=async()=>{PG.own=[{id:'arc-control',name:'Arc Control',ver:window.ov_||'5.1.62-0',on:true,raw:'running',deps:[],can:true}];return PG.own};window.hubUpdate=async p=>{for(const o of [{st:'down',pc:40},{st:'busy',pc:0},{st:'end',pc:0}]){hubSay(p.id,o);await wait(700)}window.ov_='5.1.63-0'};1""")
    E("PG.own=[];PG.all=null;arcPkgs()"); u(lambda:"5.1.63" in t()); row=pg.locator(".spage .row",has_text="Arc Control").first; row.click(); W(60); ck("Открываем" in t(),"a tap is answered at once"); [E("void [...document.querySelectorAll('.spage .row')].find(x=>x.innerText.includes('Arc Control')).click()") for _ in range(2)]; W(1400); ck(pg.locator(".sh").count()==1 and E("asked_")==1,"three taps, one question: %s"%pg.locator(".sh").count()); back(); W(300); ck(pg.locator(".sh").count()==0 and pg.locator(".spage").count()==1,"one step back leads to the list")
    pg.locator(".spage .row",has_text="Arc Control").first.click(); W(250); ck(pg.locator(".sh").count()==1 and E("asked_")==1,"the second time without waiting"); ck("5.1.62-0 → 5.1.63-0" in pg.locator(".sh").inner_text() and pg.locator(".sh .opt").count()==0,"the question at once, no card in between"); pg.locator(".sh .btn.go").click(); ck(u(lambda:"Скачивается, 40" in t(),2000),"how it goes is seen in the list"); shot("upd3"); ck(u(lambda:"Ждём, пока DSM освободится" in t(),2000) and u(lambda:"DSM заканчивает установку" in t(),2000),"step by step"); ck(u(lambda:"Последняя" in t() and "5.1.63-0" in t() and "→" not in t(),4000),"and the new version at the end")
    E("arcPkgs()"); W(700); E("closeAll();PG.own=[];PG.all=null;window.ov_=null;arcPkgs()"); u(lambda:"5.1.63" in t()); pg.locator(".spage .row",has_text="Arc Control").first.click(); W(100); back(); W(1300); ck(pg.locator(".sh").count()==0,"no card over a page that was left")
    E("closeAll();PG.own=[];PG.all=null;window.ov_=null;window.b_=document.createElement('button');b_.textContent='x';void pageOver('Arc',null,()=>[]);void ctlUp(b_,layers[layers.length-1])"); W(100); ck(E("b_.disabled&&b_.textContent")=="Проверяем","from the page of the loader: it says that it looks"); ck(u(lambda:pg.locator(".sh").count()==1 and "5.1.62-0 → 5.1.63-0" in pg.locator(".sh").inner_text()),"then the question at once"); pg.locator(".sh .btn.go").click(); ck(u(lambda:"Пакеты Arc" in t() and "Скачивается" in t(),4000),"and the list shows how it goes"); u(lambda:not E("PG.run"),6000)
    ck(not errs,"no script errors %s"%errs[:2])
main(go)
