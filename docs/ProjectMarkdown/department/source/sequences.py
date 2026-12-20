"""Render the indented service call trees as editable UML sequence pages."""
from dataclasses import dataclass, field
from pathlib import Path
import re

from draw import Page, CASES, OUT, STYLES, INK, LINE, width, write

KINDS = {'alt','else','opt','loop'}
ERROR = '#A12D3A'
BAR = 20
GAP = 14


@dataclass
class Step:
    who: str
    label: str
    children: list = field(default_factory=list)


def load(mode):
    path = Path(__file__).with_name(mode.lower()+'.txt')
    diagrams = {}
    for raw in re.split(r'(?m)^@', path.read_text(encoding='utf-8-sig'))[1:]:
        title, names, *lines = raw.strip().splitlines()
        key, note = title.split(' ',1)
        assert key not in diagrams
        lanes = dict(obj='调用者')
        for pair in names.split():
            name,kind=pair.split(':')
            assert name not in lanes and kind, pair
            lanes[name]=kind
        used = {'obj'}
        steps=[]
        levels=[steps]
        for row in lines:
            if not row.strip():
                continue
            depth=len(row)-len(row.lstrip(' '))
            assert depth%2==0 and depth//2 < len(levels), (key,row)
            levels=levels[:depth//2+1]
            node=Step(*row.strip().split(' ',1))
            assert node.who in KINDS | lanes.keys() | {'!', 'note'}, row
            if node.who in lanes:
                used.add(node.who)
                assert re.search(r'\w+\(.*\)$', node.label), row
            if node.who=='else':
                assert levels[-1][-1].who=='alt'
            levels[-1].append(node)
            levels.append(node.children)
        assert used==lanes.keys(), (mode,key,used^lanes.keys())
        assert len(steps)==1 and steps[0].label.startswith(key+'(') and steps[0].who=='s'
        diagrams[key]=(note,lanes,steps)
    assert list(diagrams)==[c[0] for c in CASES]
    return diagrams


def fit(label,limit,size=22):
    """Keep identifier tokens together, preferring a wrap after '=' or a comma."""
    for fs in range(size,17,-1):
        if width(label,fs) <= limit:
            return label,fs
        for pattern in [r'(?<==) |(?<=,) |(?<=·) ',r' |(?<=\()|(?<=,)']:
            chunks = re.split(pattern,label)
            lines=['']
            for chunk in chunks:
                sep=' ' if lines[-1] and not lines[-1].endswith('(') else ''
                joined=lines[-1]+sep+chunk
                if width(joined,fs)>limit and lines[-1]:
                    lines.append(chunk)
                else:
                    lines[-1]=joined
            if len(lines)<=3 and max(width(line,fs) for line in lines)<=limit:
                return '\n'.join(lines),fs
    raise ValueError((label,limit))


@dataclass
class Activation:
    key: str
    x: int
    top: int
    name: str
    bottom: int = 0


class Timeline:
    def __init__(self, number, case, mode, data):
        key,cn,result=case
        note,lanes,steps=data
        dark,pale=STYLES[mode]
        self.heads={}
        self.x={}
        x=52
        for who,cls in lanes.items():
            title='«MetaClass»\n: '+cls[1:] if cls.startswith('*') else who+': '+cls
            size=23 if who in ('s','obj') else 22
            w=max(236, max(width(t,size) for t in title.splitlines()) + 44)
            w=2*((w+1)//2)
            self.heads[who]=(title,w,size)
            self.x[who]=x+w//2
            x+=w+32
        # Extra space for self messages, and for the exception from the first service.
        me=set()
        def inspect(nodes,parent):
            for node in nodes:
                if node.who==parent:
                    me.add(parent)
                inspect(node.children, parent if node.who in KINDS else node.who)
        inspect(steps,'obj')
        previous=None
        pad=0
        for who in lanes:
            if previous:
                delta=max(390 if previous in me else 310, 450 if previous=='obj' else 0)
                pad+=max(0,delta-(self.x[who]+pad-self.x[previous]))
            self.x[who]+=pad
            previous=who
        self.w=max(2110,self.x[previous]+max(self.heads[previous][1]//2+56,510 if previous in me else 0))
        extra = self.w - (self.x[previous]+max(self.heads[previous][1]//2+56,510 if previous in me else 0))
        for i,who in enumerate(lanes):
            self.x[who]+=round(i*extra/(len(lanes)-1))
        self.y=330
        self.frames=[]
        self.events=[]
        self.notes=[]
        self.serial=0
        self.actors=[]
        self.active=[]
        caller=self.activate('obj',self.y)
        self.draw(steps,caller,0,result)
        self.close(caller,self.y+12)
        self.verify()
        h=caller.bottom+159
        page=Page(key,mode,f'{mode} · RBAC2 · department 顺序图 · {number:02} {key}',self.w,h)
        page.banner(f'DEPARTMENT  /  {number:02}',f'{cn}   ·   {key}',note,list(STYLES))
        page.footer('实线为同步调用，虚线为返回。红色虚线表示异常，直接返回调用者。')
        for k,(title,w,size) in self.heads.items():
            center=self.x[k]
            strong=k=='s'
            is_port=lanes[k].endswith(('Repository','Gateway'))
            fill=dark if strong else ('#EDF2F7' if k=='obj' or is_port else pale)
            stroke=dark if strong or k!='obj' and not is_port else LINE
            page.box(center-w//2,214,w,86,title,fill=fill,stroke=stroke,sw=2,
                     size=size,color='#FFFFFF' if strong else INK,bold=strong or k=='obj',
                     name='lane-'+k)
            page.edge([(center,300),(center,h-112)],dashed=True,color='#9DB0C4',sw=1.5,name='life-'+k)
        # Fragment outlines always behind active objects, including the outer caller.
        for i,(kind,guard,depth,top,bottom,split,anchor) in enumerate(self.frames):
            x=24+depth*12
            color={'opt':'#7B5A27','loop':'#285F76','alt':'#554C8A'}[kind]
            framecolor={'opt':'#C5A369','loop':'#6E99AD','alt':'#968ABE'}[kind]
            tag={'opt':'#FFF4DC','loop':'#E6F4FA','alt':'#F0EDFC'}[kind]
            page.box(x,top,self.w-2*x,bottom-top,stroke=framecolor,sw=2,name='frame-'+str(i))
            page.box(x,top,84,41,kind,fill=tag,stroke=framecolor,size=22,bold=True,color=color)
            self.guard(page,guard,anchor,top,color)
            if split:
                sy,clause=split
                page.edge([(x,sy),(self.w-x,sy)],dashed=True,color=framecolor)
                self.guard(page,clause,anchor,sy,color)
        for a in self.actors:
            page.box(a.x-BAR//2,a.top,BAR,a.bottom-a.top,fill=dark if a.key=='s' and a.x==self.x['s'] else
                     ('#E0E7EF' if a.key=='obj' else pale),
                     stroke=LINE if a.key=='obj' else dark,sw=2,name=a.name)
        for i,(rect,label,fs) in enumerate(self.notes):
            page.box(*rect,label,size=fs,fill='#F1F5FA',stroke='#9DB0C4',sw=1.5,
                     style='shape=note;size=12;',name='note-'+str(i))
        for i,(src,dst,pts,label,fs,txtbox,kind) in enumerate(self.events):
            call=kind=='call'
            color=ERROR if kind=='error' else (INK if call else dark)
            page.edge(pts,start=src.name,end=dst.name,arrow='block' if call else 'open',
                      dashed=not call,color=color,sw=2.2,filled=call,size=11,name=kind+'-'+str(i),
                      elbow=call and src.key==dst.key)
            page.box(*txtbox,label,size=fs,fill='#FFFFFF',color=color,
                     bold=not call,name='label-'+str(i))
        self.page=page

    def guard(self,page,cond,anchor,y,color):
        """Place condition in a free interval between currently active bars."""
        label='[ '+cond+' ]'
        need=width(label,21)+20
        limits=sorted(set(anchor))+[self.w-135]
        for left,right in zip(limits,limits[1:]):
            if right-left>=need+46:
                page.box(left+25,y+6,need,34,label,color=color,fill='#FFFFFF',size=21)
                return
        raise ValueError((cond,limits))

    def activate(self,who,top):
        x=self.x[who]+sum(a.key==who for a in self.active)*GAP
        a=Activation(who,x,top,'exec-'+str(len(self.actors)))
        self.active.append(a)
        self.actors.append(a)
        return a

    def close(self,a,bottom):
        a.bottom=bottom
        assert self.active.pop() is a

    def note(self,src,label):
        """Keep local computations next to their owner, without a call or an activation."""
        stops=set(self.x.values()) | {a.x for a in self.active}
        left=max(x for x in stops if x<src.x)
        right=min((x for x in stops if x>src.x),default=self.w-100)
        space=right-src.x
        use_left=space<width(label,21)+90 and src.x-left>space
        if use_left:
            space=src.x-left
        label,fs=fit(label,min(800,space-90),21)
        w=max(width(line,fs) for line in label.splitlines())+40
        h=len(label.splitlines())*(fs+9)+18
        x=src.x-w-25 if use_left else src.x+25
        self.notes.append(((x,self.y+10,w,h),label,fs))
        self.y+=h+22

    def draw(self,nodes,src,depth,result=None):
        for i,node in enumerate(nodes):
            k=node.who
            if k=='else':
                continue
            if k=='note':
                assert not node.children
                self.note(src,node.label)
                continue
            if k in KINDS:
                assert node.children
                top=self.y+14
                anchors=[a.x for a in self.active]
                self.y=top+53
                self.draw(node.children,src,depth+1)
                split=None
                if k=='alt':
                    other=nodes[i+1]
                    assert other.who=='else' and other.children
                    split=(self.y+14,other.label)
                    self.y+=65
                    self.draw(other.children,src,depth+1)
                self.frames.append((k,node.label,depth,top,self.y+14,split,anchors))
                self.y+=44
                continue
            if k=='!':
                assert depth>0 and not node.children
                self.reply(src,self.active[0],node.label,'error')
                self.y+=28
                continue
            self.serial+=1
            message=node.label.replace('= DepartmentTree(', '= new DepartmentTree(')
            label=f'{self.serial}.  {message}'
            x1=src.x
            x2=self.x[k]+sum(a.key==k for a in self.active)*GAP
            repeat=k==src.key
            if repeat:
                left=x1+22
                # A self-call label belongs in the gap before the next lifeline.
                right=min((x for x in self.x.values() if x>x1),default=self.w-116)
                limit=min(560,right-left-22)
            else:
                left=min(x1,x2)+20
                limit=abs(x2-x1)-40
            label,fs=fit(label,limit)
            w=max(width(t,fs) for t in label.splitlines())+8
            h=len(label.splitlines())*(fs+9)
            top=self.y+8
            sy=top+h+6
            if repeat:
                ty=sy+34
                pts=[(x1+10,sy),(x1+101,sy),(x1+101,ty),(x2+10,ty)]
            else:
                ty=sy
                sign=1 if x2>x1 else -1
                pts=[(x1+10*sign,sy),(x2-10*sign,ty)]
                left=(x1+x2-w)//2
            dst=self.activate(k,ty)
            self.events.append((src,dst,pts,label,fs,(left,top,w,h),'call'))
            self.y=ty+13
            self.draw(node.children,dst,depth)
            self.y=max(self.y,ty+42)
            if result is not None:
                self.reply(dst,src,'完成' if result=='void' else result,'return')
            self.close(dst,self.y)
            self.y+=12 if src.key==k else 8

    def reply(self,src,dst,label,kind):
        # A rejected nested call returns across its parents. Keep its text in
        # the clearest gap so its white background cannot erase their bars.
        stops=sorted({a.x for a in self.active if dst.x<=a.x<=src.x})
        l,r=max(zip(stops,stops[1:]), key=lambda pair:pair[1]-pair[0])
        wmax=r-l-44
        label,fs=fit(label,wmax)
        h=len(label.splitlines())*(fs+9)
        w=max(width(t,fs) for t in label.splitlines())+8
        top=self.y+9
        self.y=top+h+7
        left=(l+r-w)//2
        pts=[(src.x-10,self.y),(dst.x+10,self.y)]
        self.events.append((src,dst,pts,label,fs,(left,top,w,h),kind))

    def verify(self):
        assert len(self.actors)==self.serial+1
        for src,dst,pts,lab,fs,rect,kind in self.events:
            assert src.top<=pts[0][1]<=src.bottom and dst.top<=pts[-1][1]<=dst.bottom
            if kind=='call':
                assert dst.top==pts[-1][1] and abs(pts[-1][0]-dst.x)==10
                if src.key!=dst.key:
                    assert pts[-1][0]==dst.x+(10 if src.x>dst.x else -10)
            assert rect[1]+rect[3] < pts[0][1]
        labels=[(rect,lab,fs,src.key==dst.key) for src,dst,_,lab,fs,rect,_ in self.events]
        labels.extend((rect,lab,fs,True) for rect,lab,fs in self.notes)
        for rect,lab,fs,local in labels:
            x,y,w,h=rect
            assert all(width(s,fs)<w for s in lab.splitlines())
            if local:
                assert all(px<x or px>x+w for px in self.x.values()), lab
            for a in self.actors:
                if y < a.bottom and y+h > a.top:
                    assert x+w<=a.x-10 or x>=a.x+10, (lab,a.name,rect)
        for a in self.actors:
            assert a.bottom-a.top>=42
            for b in self.actors:
                if a!=b and a.key==b.key and a.x==b.x:
                    assert a.bottom<b.top or b.bottom<a.top
            for k,_,_,top,bottom,split,_ in self.frames:
                if top<=a.top<bottom:
                    assert a.top>top+40 and a.bottom<bottom-10
                if a.top<top<a.bottom:
                    assert a.bottom>bottom+10
                if split and top<a.top<split[0]:
                    assert a.bottom<split[0]-10


def build():
    data={mode:load(mode) for mode in STYLES}
    for i,case in enumerate(CASES,1):
        pages=[Timeline(i,case,mode,rows[case[0]]).page for mode,rows in data.items()]
        write(OUT/'sequence'/f'{i:02}-{case[0]}.drawio',pages)


if __name__=='__main__':
    build()
