"""Native draw.io primitives used by the department module diagrams. Standard library only."""
from pathlib import Path
from xml.etree import ElementTree as ET
from html import escape
from math import ceil
import re

OUT = Path(__file__).resolve().parents[1]
JAVA = OUT.parents[2] / 'rbac2-MVC/src/main/java/com/rbac2/unified'
SERVICE = JAVA / 'service'
INK, MUTED, LINE = '#17365D', '#405972', '#526D87'
FONT = 'Microsoft YaHei'
STYLES = {
    'Structured': ('#1F5396', '#E7F0FC'),
    'DDD': ('#076859', '#E1F4EF'),
    'FullPower': ('#614493', '#F0EBFB'),
}
CASES = [
    ('listDepartments', '查询部门树', 'List<DepartmentResult>'),
    ('createDepartment', '新增部门', 'DepartmentResult'),
    ('getDepartment', '查询部门详情', 'DepartmentResult'),
    ('updateDepartment', '改名与调整上级', 'DepartmentResult'),
    ('deleteDepartment', '删除部门', 'void'),
]


def width(s, size):
    """Conservative widths for mixed Java identifiers and Chinese labels."""
    def weight(c):
        if ord(c) > 255:
            return 1.03
        if c in "itfjIl :.,'|()[]":
            return .35
        if c in 'WwMm@%':
            return .96
        return .74 if c.isupper() else .62
    return ceil(sum(map(weight, s)) * size)


def text(s):
    return escape(s, quote=False).replace('\n', '<br>')


def fmt(a):
    return str(int(a)) if a == int(a) else str(round(a, 7))


def page_id(key, mode):
    return f'department-{key}-{mode.lower()}'


class Page:
    def __init__(self, key, mode, title, w, h):
        self.key, self.mode = key, mode
        self.w, self.h = w, h
        self.dark, self.pale = STYLES[mode]
        self.page = ET.Element('diagram', id=page_id(key, mode), name=title)
        model = ET.SubElement(self.page, 'mxGraphModel', grid='0', guides='1', tooltips='1',
                              connect='1', arrows='1', fold='1', page='1', pageScale='1',
                              pageWidth=str(w), pageHeight=str(h), background='#FFFFFF',
                              math='0', shadow='0', adaptiveColors='none')
        self.root = ET.SubElement(model, 'root')
        ET.SubElement(self.root, 'mxCell', id='0')
        ET.SubElement(self.root, 'mxCell', id='1', parent='0')
        self.used = {'0', '1'}
        self.sequence = 0
        self.rects = {}

    def uid(self, name=None):
        self.sequence += 1
        value = name or f'x{self.sequence}'
        assert value not in self.used, value
        self.used.add(value)
        return value

    def box(self, x, y, w, h, value='', *, fill='none', stroke='none', sw=2,
            size=22, font=FONT, color=INK, bold=False, align='center', style='',
            link=None, name=None, parent='1', markup=False):
        uid = self.uid(name)
        if parent == '1':
            assert 0 <= x < x+w <= self.w and 0 <= y < y+h <= self.h, (uid,x,y,w,h,self.w,self.h)
        else:
            pw, ph = self.rects[parent][2:]
            assert 0 <= x < x+w <= pw and 0 <= y < y+h <= ph, (uid, parent)
        self.rects[uid] = (x,y,w,h)
        css = (f'rounded=0;html=1;whiteSpace=nowrap;foldable=0;spacing=0;'
               f'fillColor={fill};strokeColor={stroke};strokeWidth={sw};'
               f'fontColor={color};fontFamily={font};fontSize={size};fontStyle={int(bold)};'
               f'align={align};verticalAlign=middle;{style}')
        label = value if markup else text(value)
        host = self.root
        props = dict(id=uid, value=label)
        if link:
            host = ET.SubElement(host, 'object', id=uid, label=label, link=link)
            props = {}
        c = ET.SubElement(host, 'mxCell', **props, parent=parent, vertex='1', style=css)
        ET.SubElement(c, 'mxGeometry', x=fmt(x), y=fmt(y), width=fmt(w), height=fmt(h),
                      **{'as': 'geometry'})
        return uid

    def edge(self, pts, *, start=None, end=None, arrow='none', dashed=False, color=LINE,
             sw=2, filled=False, size=11, name=None, parent='1', elbow=False):
        """Attach to precise points on execution bars or class borders."""
        assert len(pts) == len(set(pts)) and len(pts) >= 2, pts
        route = 'edgeStyle=elbowEdgeStyle;elbow=horizontal;' if elbow else 'edgeStyle=none;noEdgeStyle=1;'
        css = (f'html=1;rounded=0;{route}startArrow=none;'
               f'endArrow={arrow};endFill={int(filled)};endSize={size};strokeColor={color};strokeWidth={sw};')
        if dashed:
            css += 'dashed=1;dashPattern=5 4;'
        props = {}
        for obj, p, prefix, attr in [(start,pts[0],'exit','source'),(end,pts[-1],'entry','target')]:
            if obj:
                x,y,w,h = self.rects[obj]
                u,v = (p[0]-x)/w, (p[1]-y)/h
                assert 0 <= u <= 1 and 0 <= v <= 1 and (u in (0,1) or v in (0,1)), (p,obj,u,v)
                css += f'{prefix}X={fmt(u)};{prefix}Y={fmt(v)};{prefix}Perimeter=0;'
                props[attr] = obj
        c = ET.SubElement(self.root,'mxCell',id=self.uid(name),parent=parent,edge='1',style=css,**props)
        g = ET.SubElement(c,'mxGeometry',relative='1',**{'as':'geometry'})
        for obj,p,pt in [(start,pts[0],'sourcePoint'),(end,pts[-1],'targetPoint')]:
            if not obj:
                ET.SubElement(g, 'mxPoint',x=fmt(p[0]),y=fmt(p[1]),**{'as':pt})
        if len(pts)>2:
            arr=ET.SubElement(g,'Array',**{'as':'points'})
            if elbow:
                # A single handle controls the outer leg. Both ends follow the execution bars.
                (x,top),(other_x,bottom)=pts[1:-1]
                assert x==other_x
                bends=[(x,(top+bottom)/2)]
            else:
                bends=pts[1:-1]
            for x,y in bends:
                ET.SubElement(arr,'mxPoint',x=fmt(x),y=fmt(y))

    def banner(self, code, title, note, modes, *, cls=False):
        w = self.w
        self.box(0,0,w,10,fill=self.dark)
        self.box(44,38,334,64,code,fill=self.pale,color=self.dark,bold=True,size=26)
        tabs = w - 44 - 200*len(modes)
        self.box(405,29,tabs-424,78,title,align='left',size=40,bold=True,font='SimHei' if cls else FONT)
        assert width(title,40) <= tabs-420, (title,tabs)
        assert width(note,26) < w-98, note
        self.box(46,111,w-92,56,note,align='left',size=26,color=MUTED)
        for i,mode in enumerate(modes):
            current = mode == self.mode
            self.box(tabs+i*200,38,188,64,mode,size=25,bold=True,
                     color='#FFFFFF' if current else MUTED,
                     fill=self.dark if current else '#F0F4F8',
                     link=None if current else 'data:page/id,'+page_id(self.key,mode))
        self.box(44,179,w-88,2,fill='#D6DFEB')

    def footer(self, hint):
        self.box(44,self.h-87,self.w-88,2,fill='#D6DFEB')
        self.box(44,self.h-76,self.w-430,54,hint,size=21,align='left',color=MUTED)
        self.box(self.w-405,self.h-76,361,54,'RBAC2   /   MVC   /   department',
                 size=22,align='right',color=self.dark,bold=True)


def write(path, pages):
    file = ET.Element('mxfile', host='app.diagrams.net', pages=str(len(pages)))
    ids = {p.page.get('id') for p in pages}
    assert len(ids) == len(pages)
    for p in pages:
        for c in p.root:
            for attr in ('parent','source','target'):
                assert c.get(attr,'0') in p.used
            if c.get('link'):
                assert c.get('link').split(',')[-1] in ids
        file.append(p.page)
    ET.indent(file, space='  ')
    xml = ET.tostring(file, encoding='unicode')
    assert '<!--' not in xml and not re.search(r'<mxCell id="([^"]+)" parent="\1"',xml)
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(xml+'\n',encoding='utf-8')
    assert len(ET.parse(path).getroot().findall('diagram')) == len(pages)
    print(f'{path.name}   {len(pages)} pages   {sum(len(p.used) for p in pages)} cells')
