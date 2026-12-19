"""Paired class diagrams of the user use-case boundary and cooperating domain model."""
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
    def __init__(self,mode):
        super().__init__('domain',mode,f'{mode} · RBAC2 · user 领域模型类图',4200,2510)
        self.classes={}
        self.relations=[]
        self.labels=[]
        self.fp=mode=='FullPower'
        self.svc='FullPowerUserApplicationService' if self.fp else 'DddUserApplicationService'
        self.banner('USER   /   MODEL','用户领域模型   ·   '+mode,
            '目录服务装配 UserDependencies。管理者 User 加载目标用户，目标用户修改并保存自身。'
            if self.fp else '应用服务加载用户和协作数据，调用领域对象执行业务判断，再通过仓储保存变更。',
            MODES,cls=True)
        self.footer('实线表示关联，虚线表示依赖，空心三角指向接口。仅列出 user 用例相关成员，操作省略参数，下划线表示静态方法。')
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
        row=fs+(5 if name=='User' else 9)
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
                accent=(name=='User' and l=='m' and (idx in range(5,9) or idx>=15)
                        or name==self.svc and s.startswith('-'))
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
        labelw=12*len(role)+8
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
        fp=self.fp
        n=self.node
        n('JpaUserRepositoryAdapter',64,282,670,None,[],
          ['+ findById() : Optional<User>','+ save() : User','+ delete() : void'])
        n('CurrentIdentityGateway',982,300,536,PORT,[],['+ currentIdentity() : CurrentIdentity'])
        n('UserUseCase',1690,246,700,PORT,[],
          ['+ listUsers() : PageResult<UserResult>','+ createUser() : UserResult',
           '+ updateUser() : UserResult','+ batchAssignRoles() : AssignmentResult',
           '+ getMyAuthorization() : UserAuthorizationResult','+ previewMyAccess() : AccessPreviewResult'])
        n('DepartmentTree',2620,250,650,DOMAIN,[],
          ([] if fp else ['+ userQueryScope() : Set<Long>'])+
          ['+ subtreeOf() : Set<Long>','+ covers() : boolean'])
        n('Department',3500,265,536,ROOT,['- id : Long','- name : String'],['+ isRoot() : boolean'])
        n('UserRepository',64,715,670,PORT,[],
          ['+ findById() : Optional<User>','+ findByUsername() : Optional<User>',
           '+ findByDepartmentIds() : List<User>','+ findAll() : List<User>',
           '+ save() : User','+ delete() : void'])
        n('DepartmentRepository',64,1185,670,PORT,[],['+ findAll() : List<Department>'])
        n('LoginSessionRepository',64,1540,670,PORT,[],
          ['+ deleteByUserId() : void','+ save() : LoginSession'])
        if fp:
            n('UserCatalogService',986,780,548,None,[],
              ['+ currentUser() : User','+ createUser() : User','+ listUsers() : PageResult<UserResult>',
               '+ describeAuthorization()','+ previewMyAccess() : AccessPreviewResult',
               '+ toResult() : UserResult'])
            n('UserDependencies',986,1448,548,None,[],
              ['+ users() : UserRepository','+ sessions() : LoginSessionRepository',
               '+ departments() : DepartmentRepository','+ roles() : RoleRepository',
               '+ rules() : AuthorizationRuleRepository','+ constraints() : AuthorizationConstraints',
               '+ hasher() : PasswordHasher','+ tokens() : TokenService'])
        ops=['+ '+method+'()' for method,_,_ in CASES]
        if not fp:
            ops+=['- managedUser() : User','- requireAvailable() : void',
                  '- checkUserChanges() : void','- describeAuthorization()']
        n(self.svc,1750,900,700,None,[],ops,True)
        n('AuthorizationConstraints',1690,1698,700,DOMAIN,[],
          ['+ requireValidUserRoles() : void','- rejectViolations() : void'])
        active='void' if fp else 'boolean'
        ops=['*+ create() : User','+ matchesQuery() : boolean','+ transferTo() : void',
             '+ updateProfile() : void','+ requireDeletable() : void',
             '+ changeStatus() : '+active,'+ replaceRoles() : '+active,
             '+ grantRoles() : '+active,'+ revokeRoles() : '+active,
             '+ canLogin() : boolean','+ allowedOperations() : List<String>',
             '+ isActive() : boolean','+ hasPermission() : boolean',
             '+ effectivePermissions() : Set<Long>','+ login() : LoginSession']
        if fp:
            ops+=['+ attach() : User','+ managedDepartments() : Set<Long>',
                  '+ requireCanCreateUser() : void','+ viewUser() : User','+ reviseAccount() : User',
                  '+ deleteAccount() : void','+ changeAccountStatus() : User',
                  '+ assignRoles() : User','+ batchAssignRoles() : List<Long>',
                  '- validateChanges() : void','+ save() : User']
        n('User',2620,676,650,ROOT,
          ['- id : Long','- username : String','- name : String','- phone : String','- passwordHash : String'],ops)
        n('ResourceStatus',3500,710,536,'Value Object',['ACTIVE','DISABLED'],[])
        n('Role',3500,1095,632,ROOT,['- id : Long','- name : String'],['+ isActive() : boolean'])
        n('RoleHierarchy',3500,1570,536,DOMAIN,[],
          ['+ assignments() : List<Assignment>','+ permissionSources()','+ effectiveRoles() : Set<Long>',
           '+ effectivePermissions() : Set<Long>'])
        n('LoginSession',64,2062,670,ROOT,
          ['- tokenHash : byte[]','- expiresAt : Instant'],['+ isExpired() : boolean','+ logout() : void'])
        n('BusinessApplication',986,2062,548,ROOT,
          ['- id : Long','- code : String','- name : String'],['+ isActive() : boolean'])
        n('Api',1690,2062,700,ROOT,
          ['- id : Long','- operationId : String','- path : String'],['+ allows() : boolean'])
        n('PermissionCatalog',2620,2062,650,DOMAIN,[],
          ['*+ forApplications() : PermissionCatalog','+ require() : Permission',
           '+ filterActivePermissions() : Set<Long>'])
        n('Permission',3500,2062,632,ROOT,
          ['- id : Long','- code : String'],['+ belongsTo() : boolean','+ isActive() : boolean'])

    def lines(self):
        j=self.join
        def bottom(name):
            _,y,_,h=self.classes[name]
            return y+h
        j('JpaUserRepositoryAdapter','UserRepository',[(398,bottom('JpaUserRepositoryAdapter')),(398,715)],impl=True)
        j(self.svc,'UserUseCase',[(2040,900),(2040,bottom('UserUseCase'))],impl=True)
        j(self.svc,'User',[(2450,1140),(2620,1140)])
        if self.fp:
            j(self.svc,'UserCatalogService',[(1750,982),(1534,982)],'catalog')
            j('UserCatalogService','CurrentIdentityGateway',
              [(1260,780),(1260,bottom('CurrentIdentityGateway'))],'identity')
            j('UserCatalogService','UserDependencies',
              [(1260,bottom('UserCatalogService')),(1260,1448)],'dependencies')
            j('User','UserDependencies',[(2620,1590),(1534,1590)],'dependencies','0..1')
            j('UserDependencies','UserRepository',[(986,1508),(946,1508),(946,937),(734,937)],'users')
            j('UserDependencies','DepartmentRepository',[(986,1554),(908,1554),(908,1275),(734,1275)],'departments')
            j('UserDependencies','LoginSessionRepository',[(986,1674),(734,1674)],'sessions')
            j('UserDependencies','AuthorizationConstraints',[(1534,1810),(1690,1810)],'constraints')
        else:
            j(self.svc,'CurrentIdentityGateway',
              [(1780,900),(1780,721),(1260,721),(1260,bottom('CurrentIdentityGateway'))],'identity')
            j(self.svc,'UserRepository',[(1750,937),(734,937)],'users')
            j(self.svc,'DepartmentRepository',[(1750,1275),(734,1275)],'departments')
            j(self.svc,'LoginSessionRepository',[(1750,1360),(1250,1360),(1250,1674),(734,1674)],'sessions')
            j(self.svc,'AuthorizationConstraints',[(2040,bottom(self.svc)),(2040,1698)],'constraints')
            j(self.svc,'DepartmentTree',[(2280,900),(2280,610),(2800,610),(2800,bottom('DepartmentTree'))])
        j('User','DepartmentTree',[(3010,676),(3010,bottom('DepartmentTree'))])
        j('DepartmentTree','Department',[(3270,387),(3500,387)],'departments','0..*')
        j('User','Department',[(3200,676),(3200,592),(3770,592),(3770,bottom('Department'))],'department')
        j('User','ResourceStatus',[(3270,813),(3500,813)],'status')
        j('User','Role',[(3270,1224),(3500,1224)],'roles','0..*')
        j('Role','Permission',[(4090,bottom('Role')),(4090,2062)],'permissions','0..*')
        j('RoleHierarchy','Role',[(3800,1570),(3800,bottom('Role'))],'roles','0..*')
        y=bottom('User')
        j('User','RoleHierarchy',[(3270,1702),(3500,1702)] if self.fp else
          [(3270,1400),(3385,1400),(3385,1702),(3500,1702)])
        j('User','PermissionCatalog',[(3070,y),(3070,2062)])
        j('User','Api',[(2920,y),(2920,2010),(2230,2010),(2230,2062)])
        j('LoginSessionRepository','LoginSession',[(398,bottom('LoginSessionRepository')),(398,2062)])
        j('LoginSession','User',[(565,2062),(565,1965),(2780,1965),(2780,y)],'user')
        j('LoginSession','BusinessApplication',[(734,2195),(986,2195)],'application')
        j('Api','BusinessApplication',[(1690,2200),(1534,2200)],'application')
        j('PermissionCatalog','Permission',[(3270,2195),(3500,2195)],'permissions','0..*')
        j('Api','Permission',[(2160,bottom('Api')),(2160,2395),(3710,2395),(3710,bottom('Permission'))],
          'permissions','0..*')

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


def build():
    write(OUT/'user-domain.drawio',[ClassPage(mode) for mode in MODES])


if __name__=='__main__':
    build()
