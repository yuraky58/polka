"""Page test of 8.35.5: no restart while the loader is being written, and a word about ARC Control before 5.1.66."""
src=open('test/run_six.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg')+1],'run_six.py','exec'))
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; sh=lambda:pg.locator(".sh").last; P=lambda s:pg.locator(".spage").last.locator(".opt",has_text=s).first; n=lambda k,a=None:len([1 for x in K.A["log"] if x[0]==k and (a is None or x[1].get("action")==a)]); job=lambda s,**k:K.A.update(tick=-999,job=dict(success=True,status=s,step="",percent=40,message="",**k)); shows=lambda x:until(pg,lambda:pg.locator(".sh").count() and x in sh().inner_text(),6000)
    M.PK["arc-control"]=["ARC Control","5.1.30-0","running"]; K.A["pkg"]="5.1.30-0"; login(pg); W(900); boots=[]; ex=M.extra
    def extra(s,q,a,m):
        if a.endswith("Core.System") and m in("reboot","shutdown"): boots.append(m); return s.ok()
        return ex(s,q,a,m)
    M.extra=extra
    E("arcPage()"); W(900); E("closeAll();arcUpdate('5.0.16','Arc')"); until(pg,lambda:P("Обновить и пересобрать").count(),5000)
    P("Обновить и пересобрать").click(); shows("Сначала обновите"); t=sh().inner_text(); ck("5.1.30" in t and "5.1.66" in t and n("loaderUpdate","both")==0,"an old ARC Control: said before a rebuild"); ck(not pg.locator(".spage .btn",has_text="Скопировать журнал").is_visible(),"no button for a log that is not there"); pg.screenshot(path="/tmp/s/cal1.png")
    sh().locator(".opt",has_text="Продолжить").click(); shows("питание"); ck(n("loaderUpdate","both")==0,"the usual question is still asked"); back(); W(200)
    P("Только пересобрать").click(); shows("Сначала обновите"); sh().locator(".opt",has_text="Обновить ARC Control").click(); W(900); ck(n("autoUpdate")>0,"one tap leads to its update"); E("closeAll()"); W(200)
    job("running",job="both"); E("void arcBoot('dsm')"); shows("Сейчас нельзя"); ck(sh().locator(".btn.del").count()==0,"while it is written there is no restart"); pg.screenshot(path="/tmp/s/cal2.png"); sh().get_by_role("button",name="Отмена").click(); W(200)
    for a,b in (("Перезагрузить","reboot"),("Выключить","shutdown")):
        E("power()"); W(200); sh().locator(".opt",has_text=a).click(); shows("Сейчас нельзя"); ck("Сейчас нельзя" in sh().inner_text() and not boots,b+": nor by the button of DSM"); sh().get_by_role("button",name="Отмена").click(); W(200)
    job("success",job="both"); E("void arcBoot('dsm')"); shows("5 минут"); ck("5.1.30" in sh().inner_text() and sh().locator(".btn.del").count()==1 and n("loaderReboot")==0,"finished by an old one: wait a little, the choice stays"); pg.screenshot(path="/tmp/s/cal3.png"); back(); W(200)
    M.PK["arc-control"][1]="5.1.67-0"; E("void arcBoot('config')"); shows("Меню загрузчика"); t=sh().inner_text(); ck("5 минут" not in t and "https" not in t,"a new one: nothing to add, an old loader has no https"); back(); W(200)
    for k,v,w in (("arx","2.0.21",True),("arx","2.0.20",False),("arc","5.0.21",True),("arc","5.0.20",False),("","9.0.0",False)):
        E("([k,v])=>{mem.set('arckind:'+S.cur,k);mem.set('arcver:'+S.cur,v);void arcBoot('config')}",[k,v]); shows("Меню загрузчика"); ck(("https" in sh().inner_text())==w,f"{k} {v}: https {w}"); 
        if w and k=="arx": pg.screenshot(path="/tmp/s/cal4.png")
        back(); W(200)
    E("void arcBoot('dsm')"); shows("Обычная"); ck("https" not in sh().inner_text(),"an ordinary restart says nothing of the page"); back(); W(200); E("closeAll();arcUpdate('5.0.21','Arc')"); until(pg,lambda:P("Только пересобрать").count(),5000); P("Только пересобрать").click(); shows("питание"); ck("Сначала обновите" not in sh().inner_text(),"a new ARC Control: straight to the question"); back(); E("closeAll()"); W(200)
    K.A["on"]=False; E("power()"); W(200); sh().locator(".opt",has_text="Перезагрузить").click(); shows("Перезагрузить NAS?"); sh().locator(".btn.del").click(); ck(until(pg,lambda:boots==["reboot"],4000),"ARC Control is silent: the restart is not held up"); ck(not errs,f"no script errors {errs[:2]}")
main(go)
