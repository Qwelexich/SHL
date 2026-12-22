"""Private training cache from the official school notebooks splits.
Only polygon crops are read. No archive member gets extracted to the file system.
"""
from pathlib import Path
import cv2,numpy as np,zipfile,collections,random,json,sys,re,time,os,struct
cv2.setNumThreads(1)
def translation(a):
    s=(a.get('attributes',{}).get('translation') or '').strip().lower().replace('ё','е')
    s=re.sub('[‐–—−]','-',s)
    s=s.strip('«»"“”’‘ ')
    if 1<=len(s)<=19 and re.fullmatch(r'[а-яa-z0-9.,!?№§:/()+\-]+',s) and any(x.isalnum() for x in s):
        return s
    return ''
def extract(image,a):
    # Mask each separate word, rectify moderate page skew from its oriented rectangle.
    xy=np.asarray(a['segmentation'][0],np.float32).reshape(-1,2)
    if len(xy)<3:return None
    ih,iw=image.shape
    x,y,w,h=cv2.boundingRect(xy)
    x=max(0,x-3);y=max(0,y-3);w=min(iw-x,w+6);h=min(ih-y,h+6)
    if w<7 or h<9 or w*h>1500000:return None
    src=image[y:y+h,x:x+w]
    mask=np.zeros((h,w),np.uint8)
    xy-=np.array([x,y],np.float32)
    cv2.fillPoly(mask,[np.rint(xy).astype(np.int32)],255)
    ((cx,cy),(rw,rh),theta)=cv2.minAreaRect(xy)
    if theta>45:theta-=90;rw,rh=rh,rw
    if rw<1.6*rh or abs(theta)>20:theta=0
    z=cv2.calcHist([src],[0],mask,[256],[0,256]).ravel().cumsum()
    fg,bg=np.searchsorted(z,[z[-1]*0.045,z[-1]*0.82]).astype(int)
    if bg-fg<14:return None
    # Positive ink on zero. Remove faint ruling and texture.
    scale=260./(bg-fg)
    ink=np.clip((bg-src.astype(np.float32))*scale-29,0,255).astype(np.uint8)
    ink[mask==0]=0
    if theta:
        m=cv2.getRotationMatrix2D((cx,cy),theta,1)
        m[0,2]+=0.5*w-cx;m[1,2]+=0.5*h-cy
        ink=cv2.warpAffine(ink,m,(w,h))
    yy,xx=np.where(ink>90)
    if len(xx)<8:return None
    # Quantiles reduce the effect of ink from adjacent lines.
    left,right=np.quantile(xx,[0.003,0.997]).astype(int)
    top,bottom=np.quantile(yy,[0.005,0.995]).astype(int)
    ww=right-left+1;hh=bottom-top+1
    if hh<6 or ww<2 or ww>hh*17:return None
    neww=max(5,min(280,int(round(ww*26/hh))))
    return cv2.resize(ink[top:bottom+1,left:right+1],(neww,26),interpolation=cv2.INTER_AREA if hh>26 else cv2.INTER_LINEAR)
def build(split,limit):
    seed=random.Random(631)
    source=json.load(open('annotations_'+split+'.json'))
    by=collections.defaultdict(list)
    for a in source['annotations']:
        if a['category_id'] not in (0,1,2) or not a.get('segmentation'):continue
        s=translation(a)
        if s:by[a['image_id']].append((s,a))
    samples=0
    start=time.monotonic()
    with zipfile.ZipFile('images.zip') as archive,open(split+'.ink.tmp','wb') as out:
        names={Path(x).name:x for x in archive.namelist() if x.lower().endswith(('.jpg','.jpeg','.png'))}
        entries=source['images'];seed.shuffle(entries)
        for i,desc in enumerate(entries):
            name=Path(desc['file_name']).name
            gray=cv2.imdecode(np.frombuffer(archive.read(names[name]),np.uint8),cv2.IMREAD_GRAYSCALE|cv2.IMREAD_IGNORE_ORIENTATION)
            if gray.shape!=(desc['height'],desc['width']):raise ValueError((name,gray.shape,desc))
            rows=by[desc['id']]
            seed.shuffle(rows)
            for s,a in rows[:limit]:
                crop=extract(gray,a)
                if crop is None:continue
                data=s.encode('utf-8')
                out.write(struct.pack('<HH',crop.shape[1],len(data)))
                out.write(data)
                out.write(crop.tobytes())
                samples+=1
            if (i+1)%100==0:print(split,i+1,samples,round(time.monotonic()-start,1),flush=True)
    os.replace(split+'.ink.tmp',split+'.ink')
    print(split,'pages',len(entries),'crops',samples,'seconds',round(time.monotonic()-start,1),flush=True)
if __name__=='__main__':
    for s in sys.argv[1:] or ['val','train','test']:
        build(s,92 if s=='train' else 28)
