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
    E("F.grid.cols(4)"); W(400); r=E("(()=>{const t=[...document.querySelectorAll('.tile')].map(e=>[+e.dataset.i,e._y]).sort((a,b)=>a[0]-b[0]);return t.slice(0,12).map(x=>x[1])})()"); ck(len(set(r))==3,"three rows of four without a hole"); ck(E("document.querySelector('.gh').textContent").strip()!="","the month stands above")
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
    ck(not [e for e in errs if "404" not in e],"no script errors %s"%errs[:3])
main(go)
