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
    pg.locator(".spage .btn",has_text="Перезапустить").click(); pg.locator(".sh .btn").last.click() if pg.locator(".sh .btn.go").count()==0 else pg.locator(".sh .btn.go").click(); ck(u(lambda:U_["ctl"]==["stop","start"]),"the package is restarted: %s"%U_["ctl"]); ck(u(lambda:"Обновляем" not in t() and "Обновить" in t()) and E("mem.get(updKey(),null)") is None,"and can be updated again"); ck(not errs,"no script errors %s"%errs[:2])
main(go)
