"""Paired class diagrams of department management and the organization tree."""
from draw import Page, OUT, INK, MUTED, LINE, CASES, text, write
from itertools import combinations

ROOT='Aggregate Root'
DOMAIN='Domain Service'
PORT='interface'
MODES=['DDD','FullPower']


def overlap(a,b,pad=0):
    x,y,w,h=a
    u,v,l,k=b
    return x < u+l+pad and x+w+pad > u and y < v+k+pad and y+h+pad > v


def segment(a,b):
    assert a[0]==b[0] or a[1]==b[1], (a,b)
    return min(a[0],b[0]),min(a[1],b[1]),abs(a[0]-b[0]),abs(a[1]-b[1])


class ClassPage(Page):
    def __init__(self, mode):
        self.fp = mode == 'FullPower'
        super().__init__('domain', mode, f'{mode} · RBAC2 · department 领域模型类图',
                         3010, 1830 if self.fp else 1570)
        self.classes = {}
        self.relations = []
        self.labels = []
        self.svc = ('FullPower' if self.fp else 'Ddd') + 'DepartmentApplicationService'
        self.banner('DEPARTMENT / MODEL', '部门领域模型   ·   ' + mode,
            'Catalog 为 Department 装配仓储和用户归属查询接口，部门自行加载组织树、校验变更并保存或删除自身。'
            if self.fp else '应用服务从仓储加载部门、构建组织树并查询用户归属。Department 与 DepartmentTree 校验变更，应用服务负责保存或删除。',
            MODES, cls=True)
        self.footer('实线表示关联，虚线表示依赖，空心三角指向接口。parent 对应 parentId，操作省略参数，下划线表示静态方法。')
        self.nodes()
        self.lines()
        self.validate()

    def node(self,name,x,y,w,kind,fields,ops,main=False):
        """A movable native container. Header, attributes and operations are editable."""
        fs=27
        def length(s):
            return sum(1 if ord(c)>255 else .524 for c in s)
        rows=fields+[s.lstrip('*') for s in ops]
        if rows:
            fs=min(fs,int((w-36)/max(map(length,rows))))
        assert fs>=22, (name,rows,fs)
        row=fs+9
        ha=22+row*len(fields)
        hm=24+row*len(ops)
        hh=94 if kind else 74
        h=hh+ha+hm
        color=self.dark if main else INK
        head=self.dark if main else (self.pale if kind in (ROOT,DOMAIN) else '#EAF0F7')
        self.classes[name]=(x,y,w,h)
        self.box(x,y,w,h,name=name,fill='#FFFFFF',stroke=color,sw=3,
                 style='container=1;collapsible=0;recursiveResize=0;')
        self.box(1,1,w-2,hh-1,parent=name,fill=head)
        if kind:
            self.box(4,6,w-8,34,'«'+kind+'»',size=24,font='SimHei',color=MUTED,parent=name)
        titlefs=min(33,int((w-20)/(len(name)*.55)))
        assert titlefs>=26,(name,titlefs)
        self.box(4,hh-61,w-8,54,name,parent=name,size=titlefs,bold=True,
                 font='SimHei',color='#FFFFFF' if main else color)
        for offset in [hh,hh+ha]:
            self.box(0,offset,w,2,parent=name,fill=color)
        for l,items,top in [('a',fields,hh+12),('m',ops,hh+ha+13)]:
            for idx,s in enumerate(items):
                label=text(s.lstrip('*'))
                if s.startswith('*'):
                    label='<u>'+label+'</u>'
                accent = (name == 'Department' and l == 'm' and
                          s.split('(')[0][2:] in ('parentChanged','moveUnder','requireDeletable','save','update','delete')
                          or name == self.svc and s.startswith('-'))
                self.box(17,top+idx*row,w-31,row,label,font='FangSong',size=fs,
                         color=self.dark if accent else INK,bold=accent,
                         align='left',parent=name,markup=True,name=f'{name}-{l}{idx}')
        return h

    def join(self,a,b,pts,role=None,mult='1',impl=False):
        """Role and target multiplicity always sit on opposite sides of the final segment."""
        self.relations.append((a,b,pts))
        self.edge(pts,start=a,end=b,arrow='block' if impl else 'open',dashed=not role,
                  sw=2.6,color=self.dark if role else LINE,size=17 if impl else 13)
        if not role:
            return
        x,y=pts[-1]
        u,v=pts[-2]
        labelw=13*len(role)+8
        mw=24 if mult=='1' else 72
        if x==u:
            yy=y+12 if v>y else y-48
            labels=[(x-labelw-14,yy,labelw,36,role),(x+14,yy,mw,36,mult)]
        else:
            xx=x+12 if u>x else x-12-labelw
            mm=x+12 if u>x else x-12-mw
            labels=[(xx,y-44,labelw,36,role),(mm,y+8,mw,36,mult)]
        for lx,ly,lw,lh,txt in labels:
            self.labels.append(((lx,ly,lw,lh),txt))
            self.box(lx,ly,lw,lh,txt,color=self.dark,bold=True,size=24,
                     font='SimHei',fill='#FFFFFF')

    def nodes(self):
        n = self.node
        n('JpaDepartmentRepositoryAdapter', 66, 256, 710, None, [],
          ['+ findById() : Optional<Department>', '+ findAll() : List<Department>',
           '+ save() : Department', '+ delete() : void'])
        n('DepartmentRepository', 66, 678, 710, PORT, [],
          ['+ findById() : Optional<Department>', '+ findAll() : List<Department>',
           '+ save() : Department', '+ delete() : void'])
        n('JpaDepartmentUsageGateway', 66, 1500 if self.fp else 1244, 710, None, [],
          ['+ hasUsers() : boolean'])
        if self.fp:
            n('DepartmentUsageGateway', 66, 1120, 710, PORT, [], ['+ hasUsers() : boolean'])
        else:
            n('DepartmentUsageGateway', 1135, 1234, 740, PORT, [], ['+ hasUsers() : boolean'])

        use_cases = [f'+ {method}() : {result}' for method, _, result in CASES]
        n('DepartmentUseCase', 1135, 230, 740, PORT, [], use_cases)
        extra = [] if self.fp else ['- loadTree() : DepartmentTree',
                                    '- requireDepartment() : Department',
                                    '- toResult() : DepartmentResult']
        n(self.svc, 1135, 695 if self.fp else 661, 740, None, [], use_cases + extra, True)
        if self.fp:
            n('DepartmentCatalogService', 1135, 1110, 740, None, [],
              ['+ load() : Department', '+ createDepartment() : Department',
               '+ listDepartments() : List<DepartmentResult>', '+ getDepartment() : DepartmentResult',
               '+ toResult() : DepartmentResult'])
            n('DepartmentDependencies', 1135, 1510, 740, None, [],
              ['+ departments() : DepartmentRepository', '+ usageGateway() : DepartmentUsageGateway'])

        n('DepartmentTree', 2174, 230, 635, DOMAIN, ['- children : Map<Long, List<Long>>'],
          ['~ requireDepartment() : void', '+ hasChildren() : boolean',
           '+ subtreeOf() : Set<Long>', '+ covers() : boolean', '+ ensureCanMove() : void',
           '*- copy() : Department'])
        ops = ['*+ restore() : Department', '*+ create() : Department', '+ isRoot() : boolean']
        if self.fp:
            ops += ['+ attach() : Department', '+ update() : Department', '+ save() : Department',
                    '+ delete() : void', '- rename() : void', '- moveUnder() : void',
                    '- requireDeletable() : void']
        else:
            ops += ['+ parentChanged() : boolean', '+ rename() : void', '+ moveUnder() : void',
                    '+ requireDeletable() : void']
        n('Department', 2174, 732, 635, ROOT, ['- id : Long', '- name : String'], ops)

    def lines(self):
        j = self.join
        def bottom(name):
            _, y, _, h = self.classes[name]
            return y + h

        j('JpaDepartmentRepositoryAdapter', 'DepartmentRepository',
          [(421, bottom('JpaDepartmentRepositoryAdapter')), (421, 678)], impl=True)
        j(self.svc, 'DepartmentUseCase',
          [(1505, self.classes[self.svc][1]), (1505, bottom('DepartmentUseCase'))], impl=True)
        j(self.svc, 'Department', [(1875, 885), (2174, 885)])
        j('Department', 'DepartmentTree', [(2315, 732), (2315, bottom('DepartmentTree'))])
        j('DepartmentTree', 'Department',
          [(2645, bottom('DepartmentTree')), (2645, 732)], 'departments', '1..*')
        # The only null parentId belongs to the root. Represent the foreign key once.
        j('Department', 'Department',
          [(2809, 898), (2950, 898), (2950, 1052), (2809, 1052)], 'parent', '0..1')
        if self.fp:
            j('JpaDepartmentUsageGateway', 'DepartmentUsageGateway',
              [(421, 1500), (421, bottom('DepartmentUsageGateway'))], impl=True)
            j(self.svc, 'DepartmentCatalogService',
              [(1505, bottom(self.svc)), (1505, 1110)], 'catalog')
            j('DepartmentCatalogService', 'Department', [(1875, 1184), (2174, 1184)])
            j('DepartmentCatalogService', 'DepartmentDependencies',
              [(1505, bottom('DepartmentCatalogService')), (1505, 1510)], 'dependencies')
            j('Department', 'DepartmentDependencies',
              [(2488, bottom('Department')), (2488, 1606), (1875, 1606)], 'dependencies', '0..1')
            j('DepartmentDependencies', 'DepartmentRepository',
              [(1135, 1560), (1038, 1560), (1038, 820), (776, 820)], 'departments')
            j('DepartmentDependencies', 'DepartmentUsageGateway',
              [(1135, 1646), (986, 1646), (986, 1208), (776, 1208)], 'usageGateway')
        else:
            j('JpaDepartmentUsageGateway', 'DepartmentUsageGateway',
              [(776, 1322), (1135, 1322)], impl=True)
            j(self.svc, 'DepartmentRepository', [(1135, 820), (776, 820)], 'departmentRepository')
            j(self.svc, 'DepartmentUsageGateway',
              [(1505, bottom(self.svc)), (1505, 1234)], 'usageGateway')
            j(self.svc, 'DepartmentTree', [(1875, 741), (2010, 741), (2010, 432), (2174, 432)])

    def validate(self):
        x,y,w,h=self.classes[self.svc]
        assert abs(x+w/2-self.w/2)<50 and abs(y+h/2-self.h/2)<150
        for (a,ra),(b,rb) in combinations(self.classes.items(),2):
            assert not overlap(ra,rb,36),(a,b)
        for a,b,path in self.relations:
            for p,q in zip(path,path[1:]):
                for c,box in self.classes.items():
                    if c not in (a,b):
                        assert not overlap(segment(p,q),box,5),(a,b,c,p,q)
        for label,value in self.labels:
            for name,box in self.classes.items():
                assert not overlap(label,box,3),(value,name,label,box)
            for a,b,path in self.relations:
                for p,q in zip(path,path[1:]):
                    assert not overlap(segment(p,q),label,0),(a,b,value)
        for (a,la),(b,lb) in combinations(self.labels,2):
            assert not overlap(a,b,3),(la,lb)


def build(check_classes=None):
    pages = [ClassPage(mode) for mode in MODES]
    if check_classes:
        check_classes(pages)
    write(OUT/'department-domain.drawio', pages)


if __name__=='__main__':
    build()
