import glob,re,os
from PIL import Image
for f in glob.glob('build/test-results/test/*.xml'):
    s=open(f).read()
    for m in re.findall(r'<failure message="(.{0,300})',s,re.S): print('FAIL:',m)
    print('\n'.join(l[:220] for l in s.splitlines() if 'Caused by' in l or 'at app.daylens' in l)[:3000])
    print('\n'.join(sorted(set(re.findall(r'(?:CLIPPED|ELLIPSIS).*',s)))[:40]))

def pack(fs,out,h,gap=40,scale=.62):
    im=[Image.open('shots/'+f+'.png').convert('RGBA') for f in fs]; cols=[[]]; y=gap
    for i in im:
        if y+i.height+gap>h: cols.append([]); y=gap
        cols[-1].append((i,y)); y+=i.height+gap
    W=sum(max(i.width for i,_ in c)+gap for c in cols)+gap; s=Image.new('RGBA',(W,h),'#7C93A8'); x=gap
    for c in cols:
        for i,y in c: s.alpha_composite(i,(x,y))
        x+=max(i.width for i,_ in c)+gap
    s.resize((int(W*scale),int(h*scale))).save(out)
pack([f'light-home{i}' for i in range(7)]+['light-std','dark-std','empty-home2','empty-home5'],'sheet-1.png',2250,scale=.45)
pack(['light-glance','dark-glance','empty-glance','light-glance-phone','light-lock0','light-lock1','light-lock2','light-lock3','light-lockpre','empty-lock3']+[f'light-lock{i}-p{p}' for p in (1,2,3) for i in range(4)]+['empty-lock3-p1'],'sheet-2.png',3200,scale=.45)
pack(['light-page1','light-page4'],'sheet-3.png',5500,scale=.33)
