"""Page test of 8.37.1: the even grid that is the same in Photos and in Immich, and the way from one to the other and back without waiting."""
src=open('test/run_imm.py',encoding='utf-8').read(); exec(compile(src[:src.index('\ndef go(pg',300)+1],'run_imm.py','exec'))
def go(pg,ck,W,T,B,D,back,ev,shot,errs):
    E=pg.evaluate; u=lambda f,ms=6000:until(pg,f,ms); PHN[:]=[[7001,"NEW.jpg",3000001,int(time.time()*1000),False]]; login(pg)
    def pic_(r):
        q=dict(U2.parse_qsl(U2.urlparse(r.request.url).query))
        try: r.fulfill(body=O.open(R2.Request(f"http://127.0.0.1:{IP}/api/assets/{q['p']}/thumbnail?size=thumbnail",headers={"x-api-key":I.KEY})).read(),content_type="image/png")
        except Exception: r.fulfill(status=404)
    pg.route("**/photo?x=im*",pic_); next(n for n in NAS if n["id"]==CUR[0])["im"]=dict(url="http://x",home="",user="A",version="3")
    # the NAS and the phone take their time
    E("""()=>{window.late=[];window.wait_=0;const k=polkaNative.call;polkaNative.call=(i,m,a)=>{const s=String(a);if(m==='phoneNew'||/Browse\\.(Timeline|Item)|timeline\\/bucket/.test(s)){late.push(m+s.slice(0,120));setTimeout(()=>k.call(polkaNative,i,m,a),m==='phoneNew'?wait_*3:wait_)}else k.call(polkaNative,i,m,a)}}""")
    E("S.backup={...S.backup,allowed:true};S.list.find(x=>x.id===S.cur).im={url:'http://x',home:'',user:'A',version:'3'};appSet('photos','all');mem.set('cols',4);F.cols=4;wait_=700"); t0=time.time(); E("tab('photos')")
    ok="document.querySelectorAll('.tile img.ok').length"; has="F.grid&&F.grid.items&&F.grid.items.some(f=>f&&f.phone)"; ck(u(lambda:E(ok)>10),"the first opening"); dt=time.time()-t0; ck(not E(has) and dt<4,"does not wait for the pictures of the phone: %.1f s"%dt); ck(u(lambda:E(has),9000),"they come a moment later"); W(500); shot("side1")
    # even cells whatever the scale
    for c in (2,3,4,6):
        E("c=>F.grid.cols(c)",c); W(500); z=E("[...new Set([...document.querySelectorAll('.tile')].map(e=>Math.round(e.offsetWidth)))]"); ck(len(z)==1,"%d in a row: one size, %s"%(c,z)); v=E("[...document.querySelectorAll('.dayb')].filter(e=>e.offsetWidth).length"); ck((v>0)==(c<5),"days are marked where there is room: %d"%v)
        if c==3: shot("side2")
    E("F.grid.cols(4)"); W(400); r=E("(()=>{const t=[...document.querySelectorAll('.tile')].map(e=>[+e.dataset.i,e._y]).sort((a,b)=>a[0]-b[0]);return t.slice(0,12).map(x=>x[1])})()"); n_=[r.count(y) for y in sorted(set(r))]; months=E("document.querySelectorAll('.gh').length"); ck(max(n_)==4 and sum(1 for x in n_[:-1] if x<4)<months,"rows of four, shorter only at the end of a month: %s"%n_); ck(E("document.querySelector('.gh').textContent").strip()!="","the month stands above")
    # there and back
    E("document.querySelector('#list').scrollTop=2600"); W(1500); E("window.k0=F.grid.items.find(f=>f).pid"); seg=pg.locator("#app .top .seg button"); seg.nth(1).click(); ck(u(lambda:E("F.space")=="IMMICH" and E(ok)>10),"Immich"); W(300); shot("side3"); E("document.querySelector('#list').scrollTop=900"); W(1200)
    now="""k=>new Promise(r=>{late.length=0;document.querySelectorAll('#app .top .seg button')[k].click();requestAnimationFrame(()=>requestAnimationFrame(()=>r({ok:document.querySelectorAll('.tile img.ok').length,y:Math.round(document.querySelector('#list')?.scrollTop||0),sk:document.querySelectorAll('.skg').length,sp:F.space})))})"""
    for i in range(3):
        a=E(now,0); ck(a["ok"]>10 and a["sk"]==0 and a["sp"]=="SYNO.Foto" and abs(a["y"]-2600)<3,"Photos at once, at the same place: %s"%a); W(200 if i==1 else 1500); a=E(now,1); ck(a["ok"]>10 and a["sk"]==0 and abs(a["y"]-900)<3,"and Immich: %s"%a); W(200 if i==1 else 1500)
    # what has changed meanwhile comes by itself
    n=E("F.park.count()"); PHN.append([7002,"NEW2.jpg",3000002,int(time.time()*1000)-1000,False]); E(now,0); ck(u(lambda:E("F.grid.count()")==n+1,9000),"looked over quietly: %d and one more"%n); W(300); ck(E(ok)>10,"nothing blinks away")
    ck(all('"api":"SYNO.' in x or 'phoneNew' in x or 'bucket' in x for x in E("late")),"each asks its own server")
    # an album, then the other side, then back
    E("F.view='albums';draw()"); W(900); a=E(now,1); W(900); E("F.view='feed';draw()"); W(300); ck(E(ok)>10 and E("F.space")=="IMMICH","from albums too"); E("photosReload()"); ck(E("F.park")is None,"a real reload keeps nothing"); u(lambda:E(ok)>10)
    # a page drawn anew under the finger: the sign of refreshing stays in the middle
    E("tab('nas')"); W(900); cd=pg.context.new_cdp_session(pg); P=lambda k,*q:cd.send("Input.dispatchTouchEvent",{"type":"touch"+k,"touchPoints":[dict(x=q[0],y=q[1])] if q else []}); mid=E("innerWidth/2"); at_="(()=>{const e=document.querySelector('.pull');if(!e)return null;const r=e.getBoundingClientRect();return [Math.round(r.left+r.width/2),Math.round(r.top)]})()"
    for anew in (False,True):
        E("document.querySelector('#list').scrollTop=0"); r=E("(()=>{const r=document.querySelector('#list').getBoundingClientRect();return [r.left+r.width/2,r.top]})()"); P("Start",200,r[1]+60); W(30)
        if anew: E("(()=>{const o=document.querySelector('#list'),n=o.cloneNode(true);o.replaceWith(n)})()")
        for i in range(1,13): P("Move",200,r[1]+60+i*14); W(12)
        z=E(at_); P("End"); W(120); z2=E(at_); ck(z and abs(z[0]-mid)<3 and z[1]>r[1]-44 and (z2 is None or abs(z2[0]-mid)<3),"pulled%s: %s, then %s"%(", the page drawn anew" if anew else "",z,z2)); u(lambda:E(at_) is None,16000); E("draw()"); W(600)
    ck(not [e for e in errs if "404" not in e],"no script errors %s"%errs[:3])
main(go)
