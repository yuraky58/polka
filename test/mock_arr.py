"""Sonarr, Radarr, Lidarr and Seerr, as their published API descriptions have it. All titles are invented."""
import json,threading,io,time,datetime,copy,re
from http.server import ThreadingHTTPServer,BaseHTTPRequestHandler
from urllib.parse import parse_qs,urlsplit
import os; LOGF=os.environ.get("ARRLOG","")
KEY="0123456789abcdef0123456789abcdef"
def iso(d,h=20): return (datetime.datetime.now(datetime.timezone.utc).replace(hour=h,minute=0,second=0,microsecond=0)+datetime.timedelta(days=d)).strftime("%Y-%m-%dT%H:%M:%SZ")
def pic(n,w=250,h=375):
    from PIL import Image,ImageDraw
    c=[("#1c2f4a","#d9825b"),("#2d1f3d","#e0b15a"),("#163a35","#9fd0b5"),("#3a1c22","#e59a8f"),("#23303a","#86b6d9"),("#2f2a17","#d9c27a")][n%6]; im=Image.new("RGB",(w,h),c[0]); d=ImageDraw.Draw(im); r=w*(.2+.05*(n%4)); cx=w*(.3+.1*(n%5)); cy=h*.34
    d.ellipse((cx-r,cy-r,cx+r,cy+r),fill=c[1]); d.polygon([(0,h),(0,h*.7),(w*.35,h*(.5+.03*(n%4))),(w*.62,h*.72),(w*.85,h*.58),(w,h*.68),(w,h)],fill="#00000088" if 0 else tuple(int(int(c[0][i:i+2],16)*.55) for i in(1,3,5))); o=io.BytesIO(); im.save(o,"JPEG",quality=80); return o.getvalue()
Q=lambda n,i: dict(quality=dict(id=i,name=n,source="web",resolution=1080),revision=dict(version=1,real=0,isRepack=False))
img=lambda k,i,t="poster",pre="": [dict(coverType=t,url="%s/MediaCover/%s%d/%s.jpg?lastWrite=638"%(pre,k,i,t),remoteUrl="https://artworks.thetvdb.com/x/%d.jpg"%i)]
T=dict(sonarr=["Берег северных ветров","Маяк на краю","Тихая станция","Полярный экспресс 9","Дом у переправы","Стеклянный лес","Архив полуночи","Северный рейс","Каменный сад","Лето без звонков"],radarr=["Последний паром","Зимний сад","Хранитель карты","Песок и соль","Обратный отсчёт","Город под дождём","Синяя комната","Перевал"],lidarr=["Тёплый ток","Северный причал","The Paper Lanterns","Квартет Полуночи"])
PROF=lambda:[dict(id=1,name="HD-1080p",upgradeAllowed=True,cutoff=3,items=[dict(quality=dict(id=1,name="SDTV"),items=[],allowed=False),dict(id=1001,name="WEB 720p",items=[dict(quality=dict(id=5,name="WEBDL-720p"),items=[],allowed=True)],allowed=True),dict(quality=dict(id=3,name="WEBDL-1080p"),items=[],allowed=True),dict(quality=dict(id=19,name="Bluray-2160p"),items=[],allowed=False)],minFormatScore=0,cutoffFormatScore=0,minUpgradeFormatScore=1,formatItems=[dict(format=1,name="Дубляж",score=50),dict(format=2,name="CAM",score=-1000)]),dict(id=2,name="Любое",upgradeAllowed=False,cutoff=1,items=[dict(quality=dict(id=1,name="SDTV"),items=[],allowed=True)],minFormatScore=0,cutoffFormatScore=0,formatItems=[])]
def F(n,l,v,t="textbox",**k): return dict(order=0,name=n,label=l,value=v,type=t,advanced=False,privacy=k.pop("privacy","normal"),isFloat=False,**k)
def world(k,pre=""):
    S=dict(kind=k,pre=pre,log=[],cmds=[],posts=[],n=1000,tag=[dict(id=1,label="дети")],rootfolder=[dict(id=1,path={"sonarr":"/data/tv","radarr":"/data/movies","lidarr":"/data/music"}[k],accessible=True,freeSpace=3500000000000,unmappedFolders=[dict(name="Old Harbor (2019)",path="/data/x/Old Harbor (2019)")])],qualityprofile=PROF())
    ov="Небольшой портовый город живёт по расписанию паромов, пока однажды не приходит судно, которого в расписании нет."
    if k=="sonarr":
        S["series"]=[]; S["episode"]=[]
        for i,t in enumerate(T[k],1):
            se=[]; 
            for n in range(0,3+i%3):
                eps=8 if n else 1; have=eps if n<2+i%3 else (3 if i%2 else 0); have=0 if n==0 else have
                for e in range(1,eps+1):
                    off=-400+n*90+e*7 if n<2+i%3 else (e-4)*7+i%5; f=e<=have; x=dict(id=i*1000+n*100+e,seriesId=i,seasonNumber=n,episodeNumber=e,title="Серия %d"%e if e%3 else "Прилив",airDateUtc=iso(off,18+i%5),hasFile=f,monitored=n>0,overview=ov,episodeFileId=i*1000+n*100+e if f else 0)
                    if f: x["episodeFile"]=dict(id=x["id"],relativePath="Season %02d/%s - s%02de%02d.mkv"%(n,t,n,e),size=2100000000,quality=Q("WEBDL-1080p",3),mediaInfo=dict(resolution="1920x1080",videoCodec="h265",audioCodec="EAC3"))
                    S["episode"].append(x)
                se.append(dict(seasonNumber=n,monitored=n>0,statistics=dict(episodeFileCount=have,episodeCount=have if n==2+i%3 and not i%2 else eps,totalEpisodeCount=eps,sizeOnDisk=have*2100000000,percentOfEpisodes=have*100/eps)))
            c=sum(z["statistics"]["episodeCount"] for z in se if z["seasonNumber"]); h=sum(z["statistics"]["episodeFileCount"] for z in se)
            S["series"].append(dict(id=i,title=t,sortTitle=t.lower(),status="ended" if i%4==0 else "continuing",ended=i%4==0,overview=ov,network="Канал %d"%(i%3+1),images=img("",i,pre=pre),seasons=se,year=2015+i,path="/data/tv/"+t,qualityProfileId=1,seasonFolder=True,monitored=i!=5,monitorNewItems="all",runtime=48,tvdbId=70000+i,seriesType="standard",genres=["Драма"],tags=[1] if i==1 else [],added=iso(-i*9),nextAiring=iso(i%5,19) if i%4 else None,ratings=dict(votes=100,value=7.1+i/10),statistics=dict(seasonCount=len(se)-1,episodeFileCount=h,episodeCount=c,totalEpisodeCount=c+4,sizeOnDisk=h*2100000000),alternateTitles=[dict(title="fat")]*30,titleSlug="s%d"%i,certification="16+"))
    if k=="radarr":
        S["movie"]=[dict(id=i,title=t,sortTitle=t.lower(),sizeOnDisk=9000000000 if i%3 else 0,hasFile=bool(i%3),status="released" if i<7 else "inCinemas",overview=ov,inCinemas=iso(-60+i*9),digitalRelease=iso(i-4),physicalRelease=iso(i+20),images=img("",i,pre=pre),year=2018+i,path="/data/movies/%s (%d)"%(t,2018+i),qualityProfileId=1,monitored=i!=4,minimumAvailability="released",isAvailable=i<7,runtime=101+i,tmdbId=500+i,genres=["Триллер"],tags=[],added=iso(-i*5),studio="Студия Маяк",ratings=dict(tmdb=dict(value=6.5+i/10)),movieFile=dict(id=i,movieId=i,relativePath="%s.mkv"%t,path="/data/movies/x/%s.mkv"%t,size=9000000000,quality=Q("Bluray-1080p",7),mediaInfo=dict(resolution="1920x800",videoCodec="x265",audioCodec="DTS",audioChannels=5.1,audioLanguages="rus/eng",subtitles="rus")) if i%3 else None,statistics=dict(movieFileCount=1 if i%3 else 0,sizeOnDisk=9000000000 if i%3 else 0)) for i,t in enumerate(T[k],1)]
        S["collection"]=[dict(id=1,title="Паромная трилогия",monitored=False,movies=[dict(title="Последний паром",year=2019,tmdbId=501,isExisting=True),dict(title="Новый паром",year=2024,tmdbId=901,isExisting=False)],missingMovies=1,overview=ov,qualityProfileId=1,rootFolderPath="/data/movies",minimumAvailability="released")]
    if k=="lidarr":
        S["artist"]=[dict(id=i,artistName=t,sortName=t.lower(),status="continuing",overview=ov,images=img("",i,pre=pre),path="/data/music/"+t,qualityProfileId=1,metadataProfileId=1,monitored=True,monitorNewItems="all",genres=["Инди"],tags=[],added=iso(-i*6),ratings=dict(value=8.0),statistics=dict(albumCount=3,trackFileCount=18 if i%2 else 25,trackCount=25,sizeOnDisk=1900000000),foreignArtistId="mb%d"%i) for i,t in enumerate(T[k],1)]
        S["album"]=[dict(id=i*10+j,artistId=i,title=n,albumType=a,secondaryTypes=[],releaseDate=iso(-900+300*j+i),monitored=True,anyReleaseOk=True,images=img("Albums/",i*10+j,"cover",pre),statistics=dict(trackFileCount=0 if j==2 and i%2 else (10,8,7)[j],trackCount=(10,8,7)[j],sizeOnDisk=600000000),releases=[dict(id=i*100+j,title=n,monitored=True,trackCount=9,format="CD",country=["Россия"]),dict(id=i*100+j+50,title=n+" (LP)",monitored=False,trackCount=9,format="Vinyl",country=["Европа"])]) for i in range(1,5) for j,(n,a) in enumerate((("Отлив","Album"),("Приморский","Album"),("Маяк","EP")))]
        for a in S["album"]: a["artist"]=dict(id=a["artistId"],artistName=T[k][a["artistId"]-1])
        S["metadataprofile"]=[dict(id=1,name="Обычный",primaryAlbumTypes=[dict(albumType=dict(id=0,name="Album"),allowed=True),dict(albumType=dict(id=1,name="EP"),allowed=False)],secondaryAlbumTypes=[dict(albumType=dict(id=0,name="Studio"),allowed=True)],releaseStatuses=[dict(releaseStatus=dict(id=0,name="Official"),allowed=True)])]
        S["track"]=lambda a:[dict(id=a*100+n,albumId=a,trackNumber=str(n),title="Трек %d"%n,hasFile=n<6,trackFileId=a*100+n if n<6 else 0) for n in range(1,9)]
    ap={"sonarr":"series","radarr":"movie","lidarr":"artist"}[k]
    first=S[ap][0]; wt=dict(series=first,seriesId=1) if k=="sonarr" else dict(movie=first,movieId=1) if k=="radarr" else dict(artist=first,artistId=1,album=S["album"][0],albumId=10)
    ep=lambda n: dict(episode=[e for e in S["episode"] if e["seriesId"]==1][n],episodeId=[e for e in S["episode"] if e["seriesId"]==1][n]["id"]) if k=="sonarr" else {}
    S["queue"]=[dict(id=1,title="Some.Release.1080p.WEB",status="downloading",trackedDownloadStatus="ok",trackedDownloadState="downloading",size=4000000000,sizeleft=1500000000,timeleft="00:12:40",quality=Q("WEBDL-1080p",3),downloadId="D1",downloadClient="qBittorrent",indexer="Tracker",protocol="torrent",**wt,**ep(-1)),dict(id=2,title="Other.Release.720p",status="completed",trackedDownloadStatus="warning",trackedDownloadState="importPending",statusMessages=[dict(title="Other.Release.720p",messages=["No files found are eligible for import"])],size=900000000,sizeleft=0,quality=Q("WEBDL-720p",5),downloadId="D2",downloadClient="qBittorrent",indexer="Tracker",protocol="torrent",**wt,**ep(-2))]
    S["history"]=[dict(id=100-i,eventType=("grabbed","downloadFolderImported" if k!="lidarr" else "trackFileImported","downloadFailed")[i%3],date=iso(-i),sourceTitle="Some.Release.%d.1080p"%i,quality=Q("WEBDL-1080p",3),data=dict(indexer="Tracker",downloadUrl="http://prowlarr:9696/1/download?apikey=SECRETKEY&link=x",guid="http://tr/1",nzbInfoUrl="http://tr/info?passkey=SECRETKEY",message="Готово"),**wt,**ep(i%6)) for i in range(70)]
    S["blocklist"]=[dict(id=1,sourceTitle="Bad.Release.CAM",date=iso(-2),quality=Q("CAM",25),protocol="torrent",indexer="Tracker",message="Marked as failed",**{a:b for a,b in wt.items() if a in("series","movie","artist")})]
    S["indexer"]=[dict(id=1,name="Tracker",implementationName="Torznab",implementation="Torznab",configContract="TorznabSettings",enableRss=True,enableAutomaticSearch=True,enableInteractiveSearch=True,supportsRss=True,supportsSearch=True,protocol="torrent",priority=25,tags=[],fields=[F("baseUrl","URL","http://prowlarr:9696/1/"),F("apiKey","API Key","SECRETKEY",privacy="apiKey"),F("categories","Categories",[5000,5030],"select",selectOptions=[dict(value=5000,name="TV"),dict(value=5030,name="TV/SD"),dict(value=5040,name="TV/HD")]),F("minimumSeeders","Minimum Seeders",1,"number")])]
    S["downloadclient"]=[dict(id=1,name="qBittorrent",implementationName="qBittorrent",implementation="QBittorrent",configContract="QBittorrentSettings",enable=True,protocol="torrent",priority=1,removeCompletedDownloads=True,removeFailedDownloads=True,tags=[],fields=[F("host","Host","192.168.1.10"),F("port","Port",8080,"number"),F("useSsl","Use SSL",False,"checkbox"),F("username","Username","admin",privacy="userName"),F("password","Password","SECRETKEY","password",privacy="password"),F("initialState","Initial State",0,"select",selectOptions=[dict(value=0,name="Start"),dict(value=1,name="Force Start")])])]
    S["notification"]=[dict(id=1,name="Telegram",implementationName="Telegram",implementation="Telegram",configContract="TelegramSettings",onGrab=False,onDownload=True,onHealthIssue=True,supportsOnGrab=True,supportsOnDownload=True,supportsOnHealthIssue=True,includeHealthWarnings=False,tags=[],fields=[F("botToken","Bot Token","SECRETKEY",privacy="apiKey"),F("chatId","Chat ID","42")])]
    S["importlist"]=[]; S["metadata"]=[dict(id=1,name="Kodi (XBMC) / Emby",implementationName="Kodi (XBMC) / Emby",implementation="Xbmc",enable=False,tags=[],fields=[F("seriesMetadata","Series Metadata",True,"checkbox")])]
    S["customformat"]=[dict(id=1,name="Дубляж",includeCustomFormatWhenRenaming=False,specifications=[dict(name="Dub",implementation="ReleaseTitleSpecification",negate=False,required=True,fields=[F("value","Regular Expression","dub")])]),dict(id=2,name="CAM",includeCustomFormatWhenRenaming=False,specifications=[])]
    S["qualitydefinition"]=[dict(id=1,quality=dict(id=1,name="SDTV"),title="SDTV",weight=1,minSize=2,maxSize=100,preferredSize=95),dict(id=2,quality=dict(id=3,name="WEBDL-1080p"),title="WEBDL-1080p",weight=9,minSize=5,maxSize=None,preferredSize=None)]
    S["releaseprofile"]=[]; S["delayprofile"]=[dict(id=1,enableUsenet=True,enableTorrent=True,preferredProtocol="torrent",usenetDelay=0,torrentDelay=60,bypassIfHighestQuality=True,order=2147483647,tags=[])]; S["remotepathmapping"]=[]; S["exclusions" if k=="radarr" else "importlistexclusion"]=[dict(id=1,title="Нежданный",movieTitle="Нежданный",movieYear=2020,artistName="Нежданный")]
    S["backup"]=[dict(id=5,name="%s_backup_v4.zip"%k,time=iso(-3),size=5200000,type="scheduled")]
    S["config"]=dict(naming=dict(id=1,renameEpisodes=True,replaceIllegalCharacters=True,colonReplacementFormat=4,standardEpisodeFormat="{Series Title} - S{season:00}E{episode:00}",seriesFolderFormat="{Series Title}",newThing="x"),mediamanagement=dict(id=1,recycleBin="",recycleBinCleanupDays=7,downloadPropersAndRepacks="preferAndUpgrade",copyUsingHardlinks=True,fileDate="none",importExtraFiles=False,extraFileExtensions="srt"),indexer=dict(id=1,minimumAge=0,retention=0,maximumSize=0,rssSyncInterval=15),downloadclient=dict(id=1,enableCompletedDownloadHandling=True,autoRedownloadFailed=True),importlist=dict(id=1,listSyncLevel="disabled"),metadataprovider=dict(id=1,writeAudioTags="no",scrubAudioTags=False))
    S["command"]=[dict(id=1,name="RssSync",commandName="Rss Sync",status="completed",ended=iso(0,0),message="Готово")]
    return S
APP=dict(sonarr="Sonarr",radarr="Radarr",lidarr="Lidarr")
def arr(S,m,p,q,b,raw):
    """m: method, p: path without /api/vN, q: {name:[values]}, b: body. Returns (code, object)."""
    k=S["kind"]; g=lambda n,d=None:(q.get(n) or [d])[0]; it={"sonarr":"series","radarr":"movie","lidarr":"artist"}[k]; iid={"sonarr":"seriesId","radarr":"movieId","lidarr":"artistId"}[k]; s=p.split("/")
    page=lambda l:(200,dict(page=int(g("page",1)),pageSize=int(g("pageSize",10)),totalRecords=len(l),records=l[(int(g("page",1))-1)*int(g("pageSize",10)):][:int(g("pageSize",10))]))
    if p=="system/status": return 200,dict(appName=APP[k],version="4.0.17.2952" if k=="sonarr" else "5.26.2",instanceName=APP[k],urlBase=S["pre"])
    if p=="system/task": return 200,[dict(id=1,name="Rss Sync",taskName="RssSync",interval=15,lastExecution=iso(0,1)),dict(id=2,name="Backup",taskName="Backup",interval=10080,lastExecution=iso(-3))]
    if p=="system/backup": return 200,S["backup"]
    if p.startswith("system/backup/") and m=="DELETE": S["backup"]=[]; return 200,{}
    if p=="system/restart": S["restart"]=True; return 200,{}
    if p=="health": return 200,[dict(id=1,source="IndexerStatusCheck",type="warning",message="Indexers unavailable due to failures: Tracker",wikiUrl="https://wiki")] if k=="sonarr" else []
    if p.endswith("/lookup") and "awaysource" in str(q): return 503,dict(message="Search failed. Name does not resolve",description="NzbDrone.Core...")
    if p=="diskspace": return 200,[dict(path="/data",label="",freeSpace=3500000000000,totalSpace=14000000000000)]
    if p=="queue/status": return 200,dict(totalCount=len(S["queue"]),errors=False,warnings=any(x["trackedDownloadStatus"]=="warning" for x in S["queue"]))
    if p=="queue/details": return 200,[x for x in S["queue"] if (str(x.get(iid))==g(iid) if g(iid) else str(x.get("albumId")) in q.get("albumIds",[]))]
    if p=="queue": return page(S["queue"])
    if s[0]=="queue" and m=="DELETE": # with one row the whole download goes, as in the real ones
        S["qdel"]={a:v[0] for a,v in q.items()}; d={x["downloadId"] for x in S["queue"] if x["id"] in (b["ids"] if s[1]=="bulk" else [int(s[1])])}; S["qone"]=S.get("qone",0)+1
        if not d: return 404,dict(message="NotFound")
        S["queue"]=[x for x in S["queue"] if x["downloadId"] not in d]; return 200,{}
    if S.get("warn") and m in("PUT","POST") and s[0]=="indexer" and s[-1]!="test" and g("forceSave")!="true": return 400,[dict(isWarning=True,propertyName="",errorMessage="No results were returned from your indexer")]
    if p=="manualimport" and g(iid) and not g("downloadId") and k!="lidarr": return 200,[dict(id=1,path="/data/x/library.mkv",relativePath="library.mkv",name="library",size=1,quality=Q("WEBDL-720p",5),languages=[],rejections=[])]
    if p=="command": 
        if m=="GET": return 200,S["command"]
        S["cmds"].append(b); return 201,dict(id=9,name=b["name"],status="queued")
    if p=="calendar":
        a,z=g("start"),g("end"); inn=lambda t:t and a[:19]<=t[:19]<=z[:19]
        if k=="sonarr": return 200,[dict(e,series=S["series"][e["seriesId"]-1]) for e in S["episode"] if inn(e["airDateUtc"]) and (e["monitored"] or g("unmonitored")=="true")]
        if k=="radarr": return 200,[x for x in S["movie"] if any(inn(x.get(d)) for d in("inCinemas","digitalRelease","physicalRelease"))]
        return 200,[x for x in S["album"] if inn(x["releaseDate"])]
    if s[0]=="wanted":
        if k=="sonarr": l=[dict(e,series=S["series"][e["seriesId"]-1]) for e in S["episode"] if not e["hasFile"] and e["airDateUtc"]<iso(0) and e["monitored"]]
        elif k=="radarr": l=[x for x in S["movie"] if not x["hasFile"] and x["monitored"]]
        else: l=[x for x in S["album"] if not x["statistics"]["trackFileCount"]]
        return page(l if s[1]=="missing" else l[:1])
    if p=="history": return page([x for x in S["history"] if not g("episodeId") or str(x.get("episodeId"))==g("episodeId")])
    if p=="history/"+it: return 200,[x for x in S["history"] if str(x[iid])==g(iid)]
    if p.startswith("history/failed/"): S["failed"]=int(s[2]); return 200,{}
    if p=="release":
        if m=="POST": S["grab"]=b; return 200,b
        if S.get("slow"): time.sleep(S["slow"])
        return 200,[dict(guid="http://tr/%d?passkey=SECRETKEY"%i,title=("Release.Name.S02.%dp.WEB-DL.DUB"%r),quality=Q("WEBDL-%dp"%r,3),size=2000000000+i*900000000,indexer="Tracker",indexerId=1,seeders=40-i*9,leechers=2,protocol="torrent",age=i*3,rejected=i==2,rejections=["Quality is not wanted in profile"] if i==2 else [],releaseWeight=i,downloadUrl="http://prowlarr:9696/dl?apikey=SECRETKEY",magnetUrl="magnet:?x",customFormatScore=50 if not i else 0,customFormats=[dict(id=1,name="Дубляж")] if not i else [],languages=[dict(id=11,name="Russian")]) for i,r in enumerate((1080,1080,2160))]
    if p=="manualimport": e=[x for x in S.get("episode",[]) if x["seriesId"]==1][-1:]; return 200,[dict(id=1,path="/downloads/a/one.mkv",relativePath="one.mkv",folderName="a",name="one",size=900000000,quality=Q("WEBDL-720p",5),languages=[dict(id=11,name="Russian")],downloadId=g("downloadId"),rejections=[],**({"series":S["series"][0],"seasonNumber":1,"episodes":e} if k=="sonarr" else {"movie":S["movie"][0]} if k=="radarr" else {"artist":S["artist"][0],"album":S["album"][0],"albumReleaseId":100,"tracks":[dict(id=1,trackNumber="1")]})),dict(id=2,path="/downloads/a/what.mkv",relativePath="what.mkv",folderName="a",name="what",size=700000000,quality=Q("Unknown",0),languages=[],downloadId=g("downloadId"),rejections=[dict(reason="Unknown Series",type="permanent")])]
    if p=="rename": return 200,[{iid:1,{"sonarr":"episodeFileId","radarr":"movieFileId","lidarr":"trackFileId"}[k]:7,"existingPath":"Season 01/old name.mkv","newPath":"Season 01/Новое имя - S01E01.mkv"}]
    if p=="retag": return 200,[dict(trackFileId=3,path="/data/music/a.flac",changes=[dict(field="Title",oldValue="a",newValue="б")])]
    if p=="log": return page([dict(id=1,time=iso(0,2),level="error" if g("level")=="error" else "warn",logger="DownloadService",message="Couldn't add release",exception="System.Exception: at line 1")])
    if p=="filesystem": at=g("path","/"); return 200,dict(parent="/" if at!="/" else None,directories=[dict(name=n,path=at.rstrip("/")+"/"+n) for n in("data","downloads")],files=[])
    if s[0]=="config":
        c=S["config"].get(s[1]); 
        if c is None: return 404,dict(message="NotFound")
        if m=="PUT": S["config"][s[1]]=b
        return 200,S["config"][s[1]]
    if p==it+"/lookup" or p=="album/lookup":
        if p[:5]=="album": return 200,[dict(S["album"][0]),dict(title="Новая волна",foreignAlbumId="x1",albumType="Album",releaseDate=iso(-30),artist=dict(artistName="Новый голос",foreignArtistId="mb9"),images=[])]
        new=dict(title="Старая гавань",sortTitle="старая гавань",year=2024,overview="Новый сериал.",images=[dict(coverType="poster",url="/MediaCoverProxy/abc/p.jpg",remoteUrl="https://artworks.thetvdb.com/p.jpg")],network="Канал 1",status="continuing",tvdbId=999,titleSlug="x",seasons=[dict(seasonNumber=1,monitored=True)],seriesType="standard") if k!="lidarr" else dict(artistName="Новый голос",foreignArtistId="mb9",images=[],overview="Дуэт.",disambiguation="Казань")
        return 200,[S[it][0],new] if "none" not in g("term","") else []
    if p==it+"/editor":
        for x in S[it]:
            if x["id"] in b[iid+"s"]: x.update({a:v for a,v in b.items() if a in("monitored","qualityProfileId")})
        S["editor"]=(m,b)
        if m=="DELETE": S[it]=[x for x in S[it] if x["id"] not in b[iid+"s"]]
        return 200,{}
    if p=="episode/monitor":
        for e in S["episode"]:
            if e["id"] in b["episodeIds"]: e["monitored"]=b["monitored"]
        return 202,{}
    if p=="album/monitor":
        for e in S["album"]:
            if e["id"] in b["albumIds"]: e["monitored"]=b["monitored"]
        return 202,{}
    if p=="episode": return 200,[e for e in S["episode"] if str(e["seriesId"])==g("seriesId") and str(e["seasonNumber"])==g("seasonNumber",str(e["seasonNumber"]))]
    if p=="track": return 200,S["track"](int(g("albumId")))
    if p=="trackfile" : return 200,[dict(id=t["trackFileId"],path="/data/music/%d.flac"%t["id"],size=30000000,quality=Q("FLAC",6)) for t in S["track"](int(g("albumId"))) if t["hasFile"]]
    if p=="album" and m=="GET": return 200,[a for a in S["album"] if str(a["artistId"])==g("artistId")]
    if s[0] in("episodefile","moviefile","trackfile") and m=="DELETE": S["fdel"]=int(s[1]); return 200,{}
    if p=="tag/detail": return 200,[dict(t,delayProfileIds=[],indexerIds=[],seriesIds=[1] if t["id"]==1 else []) for t in S["tag"]]
    if p.endswith("/schema"):
        if s[0]=="qualityprofile": x=copy.deepcopy(S["qualityprofile"][0]); x.update(id=0,name=""); return 200,x
        x=copy.deepcopy(S[s[0]][0]) if S[s[0]] else dict(name="",implementationName="Trakt List",implementation="Trakt",enableAutomaticAdd=True,searchForMissingEpisodes=True,shouldMonitor="all",rootFolderPath="",qualityProfileId=0,seriesType="standard",tags=[],fields=[F("listName","List Name","")]); x.pop("id",0); x["name"]=""; x["presets"]=[]; [f.update(value="" if isinstance(f["value"],str) else f["value"]) for f in x["fields"]]; return 200,[x,dict(x,implementationName="Newznab",protocol="usenet")]
    if s[-1]=="test": S["tested"]=b; f={y["name"]:y.get("value") for y in b.get("fields",[])}; return (400,[dict(propertyName="",errorMessage="Unable to connect to http://prowlarr:9696/1/api?apikey=SECRETKEY")]) if f.get("minimumSeeders")==99 else (200,{})
    if s[0] in S and isinstance(S[s[0]],list):
        l=S[s[0]]
        if len(s)==1 and m=="GET": return 200,l
        if len(s)==1 and m=="POST":
            S["posts"].append((p,b))
            if b.get("title")=="Уже есть": return 400,[dict(propertyName="TvdbId",errorMessage="This series has already been added")]
            S["n"]+=1; b=dict(b,id=S["n"]); l.append(b); return 201,b
        x=[y for y in l if str(y["id"])==s[1]]
        if not x: return 404,dict(message="NotFound")
        if m=="GET": return 200,x[0]
        if m=="PUT": b["id"]=x[0]["id"]; l[l.index(x[0])]=b; S["put"]=(p,b,{a:v[0] for a,v in q.items()}); return 202,b
        if m=="DELETE": l.remove(x[0]); S["del"]=(p,{a:v[0] for a,v in q.items()}); return 200,{}
    return 404,dict(message="NotFound")
def sworld():
    ti=T["radarr"]+T["sonarr"]; R=dict(perm=2,log=[],posts=[],user=dict(id=1,displayName="Анна",email="anna@example.org",permissions=2,requestCount=4,plexToken="SECRETKEY",avatar="x"))
    R["cat"]=[dict(id=i+1,mediaType="movie" if i<8 else "tv",**({"title":t,"releaseDate":"20%d-03-01"%(17+i%8)} if i<8 else {"name":t,"firstAirDate":"20%d-03-01"%(15+i%8)}),posterPath="/p%d.jpg"%(i+1),overview="Небольшой портовый город живёт по расписанию паромов.",voteAverage=6.4+i%3,mediaInfo=dict(id=i+1,tmdbId=i+1,status=(5,3,2,4)[i%4],mediaType="movie" if i<8 else "tv") if i%3==0 else None) for i,t in enumerate(ti)]
    U2=dict(id=2,displayName="Борис",email="b@example.org",permissions=32,requestCount=2)
    R["req"]=[dict(id=1,status=1,type="movie",is4k=False,createdAt=iso(-1),requestedBy=U2,media=dict(id=3,tmdbId=3,status=2,mediaType="movie"),seasons=[]),dict(id=2,status=2,type="tv",is4k=False,createdAt=iso(-3),requestedBy=R["user"],media=dict(id=10,tmdbId=10,status=3,mediaType="tv"),seasons=[dict(seasonNumber=1),dict(seasonNumber=2)]),dict(id=3,status=4,type="movie",is4k=True,createdAt=iso(-5),requestedBy=U2,media=dict(id=5,tmdbId=5,status=1,mediaType="movie"),seasons=[])]
    R["iss"]=[dict(id=1,issueType=3,status=1,createdAt=iso(-2),createdBy=U2,media=dict(id=1,tmdbId=1,mediaType="movie"),comments=[dict(id=1,user=U2,message="Субтитры отстают на пару секунд",createdAt=iso(-2))])]; R["users"]=[R["user"],U2]; return R
def seerr(R,m,p,q,b,me):
    g=lambda n,d=None:(q.get(n) or [d])[0]; s=p.split("/"); pg=lambda l:(200,dict(pageInfo=dict(pages=1,pageSize=20,results=len(l),page=1),results=l[int(g("skip",0)):][:int(g("take",20))]))
    if p=="status": return 200,dict(version="3.0.1",commitTag="v3.0.1",updateAvailable=False)
    if not me: return 403,dict(status=403,error="You do not have permission to access this endpoint")
    if p=="auth/me": return 200,dict(R["user"],permissions=R["perm"])
    if p=="request/count": return 200,dict(total=len(R["req"]),pending=len([x for x in R["req"] if x["status"]==1]))
    if s[0]=="discover": l=[x for x in R["cat"] if s[1]=="trending" or x["mediaType"]==("tv" if s[1]=="tv" else "movie")]; l=l[::-1] if "upcoming" in p else l; return 200,dict(page=int(g("page",1)),totalPages=2,totalResults=len(l)*2,results=l)
    if p=="search": l=[x for x in R["cat"] if g("query").lower() in (x.get("title") or x.get("name")).lower()]; return 200,dict(page=1,totalPages=1,results=l+[dict(id=99,mediaType="person",name="Человек")])
    if s[0] in("movie","tv") and len(s)==2:
        x=[y for y in R["cat"] if str(y["id"])==s[1]]; 
        if not x: return 404,dict(message="Unable to retrieve")
        x=copy.deepcopy(x[0]); mi=x.get("mediaInfo") or dict(id=int(s[1]),status=1,tmdbId=int(s[1])); mi["requests"]=[r for r in R["req"] if r["media"]["tmdbId"]==x["id"]]
        if s[0]=="tv": x.update(numberOfSeasons=3,seasons=[dict(seasonNumber=n,episodeCount=8,airDate="2020-01-01") for n in range(0,4)],externalIds=dict(tvdbId=555)); mi["seasons"]=[dict(seasonNumber=1,status=5)] if mi["status"]>2 else []
        x.update(genres=[dict(id=1,name="Драма")],runtime=104,mediaInfo=mi); return 200,x
    if s[-1] in("recommendations","similar"): return 200,dict(page=1,totalPages=1,results=R["cat"][4:9])
    if p=="request":
        if m=="POST": R["posts"].append(b); R["req"].append(dict(id=len(R["req"])+10,status=2 if R["perm"]&18 else 1,type=b["mediaType"],is4k=b["is4k"],createdAt=iso(0),requestedBy=R["user"],media=dict(id=b["mediaId"],tmdbId=b["mediaId"],status=3,mediaType=b["mediaType"]),seasons=[dict(seasonNumber=n) for n in b.get("seasons",[])])); return 201,R["req"][-1]
        f=g("filter"); return pg([r for r in R["req"] if f=="all" or r["status"]=={"pending":1,"approved":2,"failed":4}.get(f,0)])
    if s[0]=="request":
        r=[x for x in R["req"] if str(x["id"])==s[1]]; 
        if m=="DELETE": R["req"].remove(r[0]); return 204,None
        if m=="POST":
            if not R["perm"]&18: return 403,dict(message="no")
            r[0]["status"]={"approve":2,"decline":3,"retry":2}[s[2]]; return 200,r[0]
    if p=="service/radarr" or p=="service/sonarr": return 200,[dict(id=0,name="Основной",is4k=False,isDefault=True,activeProfileId=1,activeDirectory="/data"),dict(id=1,name="4K",is4k=True,isDefault=True,activeProfileId=1,activeDirectory="/data4k")]
    if s[0]=="service": return 200,dict(server=dict(id=0,activeProfileId=2,activeDirectory="/data"),profiles=[dict(id=1,name="Любое"),dict(id=2,name="HD-1080p")],rootFolders=[dict(id=1,path="/data",freeSpace=1)],tags=[])
    if p=="issue":
        if m=="POST": R["posts"].append(b); return 201,b
        return pg([x for x in R["iss"] if x["status"]==(1 if g("filter")=="open" else 2)])
    if s[0]=="issue":
        x=[y for y in R["iss"] if str(y["id"])==s[1]][0]
        if m=="POST" and s[2]=="comment": x["comments"].append(dict(id=9,user=R["user"],message=b["message"],createdAt=iso(0)))
        elif m=="POST": x["status"]={"resolved":2,"open":1}[s[2]]
        return 200,x
    if s[0]=="media": R["media"]=(m,p,b); return 200,{}
    if p=="user": return pg(R["users"])
    if s[-1]=="quota": return 200,dict(movie=dict(days=7,limit=10,used=6,remaining=4),tv=dict(days=7,limit=0,used=0))
    if s[-1]=="requests": return pg(R["req"][:1])
    return 404,dict(message="NotFound")
def tworld():
    f=lambda n:[dict(id=i,path="%s/%s"%(n,x),length=z) for i,(x,z) in enumerate((("Серия 1.mkv",1900000000),("Серия 2.mkv",2000000000),("обложка.jpg",200000)),1)]
    return dict(l=[dict(title="Маяк на краю",name="Lighthouse.S01",hash="a"*40,category="tv",poster="https://image.tmdb.org/t/p/w300/p1.jpg",stat=3,stat_string="Torrent working",torrent_size=3900200000,download_speed=9200000.0,active_peers=14,total_peers=51,connected_seeders=9,timestamp=1766000000,file_stats=f("Lighthouse")),dict(title="Зимний сад",hash="b"*40,category="movie",poster="",stat=5,stat_string="Torrent in db",torrent_size=8000000000,timestamp=1765000000,data=json.dumps({"TorrServer":{"Files":[dict(id=1,path="Winter.mkv",length=8000000000)]}}))],seen=[dict(hash="a"*40,file_index=1,timecode=640)],sets=dict(CacheSize=67108864,PreloadCache=50,ReaderReadAHead=95,UseDisk=False,TorrentsSavePath="",ConnectionsLimit=25,DisableUpload=False,RetrackersMode=1,TMDBSettings=dict(APIKey="SECRETKEY"),TorznabUrls=[dict(Host="http://x",Key="SECRETKEY")],Mystery=7),posts=[],log=[],login=None)
def torr(W,p,b,raw,ct):
    if p=="torrent/upload": W["up"]=raw; return (200,W["l"][0]) if b"d8:announce" in raw else (200,None)
    a=b.get("action"); x=[y for y in W["l"] if y["hash"]==b.get("hash")]
    if p=="torrents":
        if a!="list" and a!="get": W["posts"].append(b)
        if a=="list": return 200,W["l"]
        if a=="get": return (200,x[0]) if x else (404,None)
        if a=="add": y=dict(title=b.get("title") or "Новый",hash="c"*40,category=b.get("category"),stat=1,stat_string="Torrent getting info",timestamp=1767000000); W["l"].append(y); return 200,y
        if a=="set": x[0].update(title=b["title"],category=b["category"],poster=b["poster"])
        if a=="rem": W["l"].remove(x[0])
        if a=="wipe": W["l"][:]=[]
        return 200,None
    if p=="viewed":
        if a=="list": return 200,W["seen"]
        W["seen"]=[s for s in W["seen"] if (s["hash"],s["file_index"])!=(b["hash"],b["file_index"])]+([dict(hash=b["hash"],file_index=b["file_index"],timecode=0)] if a=="set" else []); return 200,None
    if p=="settings":
        if a=="set": W["sets"]=b["sets"]; return 200,None
        return 200,W["sets"]
    return 404,None
def serve(port,kind,pre="",W=None):
    W=W or (tworld() if kind=="torr" else sworld() if kind=="seerr" else world(kind,pre)); W.setdefault("key",KEY); W["heads"]=[]; root=pre+("/api/v1/" if kind in("seerr","lidarr") else "/api/v3/")
    class H(BaseHTTPRequestHandler):
        protocol_version="HTTP/1.1"
        def log_message(s,*a): pass
        def out(s,c,b=b"",t="application/json",**h):
            s.send_response(c); s.send_header("Content-Type",t); [s.send_header(k.replace("_","-"),v) for k,v in h.items()]; 
            if c!=204: s.send_header("Content-Length",str(len(b)))
            s.end_headers(); s.wfile.write(b) if c!=204 else None
        def go(s):
            n=int(s.headers.get("Content-Length") or 0); raw=s.rfile.read(n); u=urlsplit(s.path); q=parse_qs(u.query); W["heads"].append((s.command,u.path,s.headers.get("X-Api-Key"),s.headers.get("Cookie")))
            if kind=="torr" and not W.get("html"):
                import base64
                if u.path=="/echo": return s.out(200,b"MatriX.142","text/plain")
                if W["login"] and s.headers.get("Authorization")!="Basic "+base64.b64encode(W["login"].encode()).decode(): return s.out(401,b"")
                multi="multipart" in (s.headers.get("Content-Type") or ""); c,o=torr(W,u.path[1:],{} if multi or not raw else json.loads(raw),raw,""); return s.out(c,json.dumps(o,ensure_ascii=False).encode() if o is not None else b"")
            if W.get("html"): return s.out(200,b"<!doctype html><title>x</title>","text/html")
            if u.path==pre+"/ping" and kind!="seerr": return s.out(200,b'{"status":"OK"}')
            if "/imageproxy/" in u.path: return s.out(404,b'{"message":"Image caching is disabled."}') if not W.get("proxy") else s.out(200,pic(int(re.findall(r"p(\d+)",u.path)[-1])),"image/jpeg")
            if not u.path.startswith(root): return s.out(302,b"",Location=pre+"/login")
            p=u.path[len(root):]; b=json.loads(raw) if raw else {}; W["log"].append((s.command,p,q,b)); LOGF and open(LOGF,"a").write(json.dumps([kind,s.command,u.path,q,b if raw else None])+"\n"); good=s.headers.get("X-Api-Key")==W["key"]
            if kind=="seerr":
                if p in("auth/local","auth/jellyfin"):
                    if b.get("password")!="p&ss=ё" or b.get("email" if p=="auth/local" else "username") not in("anna@example.org","anna"): return s.out(403,b'{"message":"Access denied."}')
                    W["sid"]="s%d"%len(W["log"]); return s.out(200,json.dumps(W["user"]).encode(),Set_Cookie="connect.sid=%s; Path=/; HttpOnly"%W["sid"])
                me=good or W.get("sid") and "connect.sid="+W["sid"] in (s.headers.get("Cookie") or ""); c,o=seerr(W,s.command,p,q,b,me)
            else:
                if not good: return s.out(401,b'{"error":"Unauthorized"}')
                if p.startswith("mediacover/"): return s.out(200,pic(int(re.findall(r"/(\d+)/",p)[0])),"image/jpeg")
                c,o=arr(W,s.command,p,q,b,raw)
            s.out(c,json.dumps(o,ensure_ascii=False).encode() if o is not None else b"")
        do_GET=do_POST=do_PUT=do_DELETE=go
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1",port),H).serve_forever,daemon=True).start(); return W
