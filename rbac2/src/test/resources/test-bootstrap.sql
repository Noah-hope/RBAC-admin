-- 测试专用初始化数据；表由 JPA 创建，与完整初始化脚本保持相同的基础授权。
CREATE TABLE IF NOT EXISTS sys_application_role_code (
    application_id BIGINT NOT NULL REFERENCES sys_application(id),
    role_id BIGINT NOT NULL REFERENCES sys_role(id) ON DELETE CASCADE,
    role_code VARCHAR(64) NOT NULL,
    PRIMARY KEY (application_id, role_id, role_code)
);

INSERT INTO sys_role (name, description, role_type) VALUES
    ('总管理员', '', 'TOTAL_ADMIN'),
    ('部门管理员', '', 'DEPARTMENT_ADMIN');

INSERT INTO sys_application (code, name) VALUES ('permission-center', '权限管理中心');

SET @app=(SELECT id FROM sys_application WHERE code='permission-center');
INSERT INTO sys_permission(application_id,name,code,type) VALUES(@app,'应用与权限','application:view','MENU');
INSERT INTO sys_permission(application_id,name,code,type) VALUES(@app,'角色管理','role:view','MENU');
INSERT INTO sys_permission(application_id,name,code,type) VALUES(@app,'用户与部门','user:view','MENU');
INSERT INTO sys_permission(application_id,name,code,type) VALUES(@app,'用户授权','assignment:view','MENU');
INSERT INTO sys_permission(application_id,name,code,type) VALUES(@app,'操作记录','audit:view','MENU');
INSERT INTO sys_permission(application_id,name,code,type) VALUES(@app,'权限申请审核','request:view','MENU');
INSERT INTO sys_permission(application_id,name,code,type) VALUES(@app,'角色创建申请','roleRequest:view','MENU');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'listApplications','GET','/api/v1/applications');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='application:view';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='application:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'新增应用','application:create','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'createApplication','POST','/api/v1/applications');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='application:create';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='application:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'修改应用名称','application:update','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'updateApplication','PATCH','/api/v1/applications/{applicationId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='application:update';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'getApplicationPermissionTree','GET','/api/v1/applications/{applicationId}/permissions');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='application:view';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='application:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'登记菜单或按钮权限','permission:create','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'createPermission','POST','/api/v1/applications/{applicationId}/permissions');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='permission:create';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='application:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'保存权限资料和关联接口','permission:update','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'updatePermission','PATCH','/api/v1/applications/{applicationId}/permissions/{permissionId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='permission:update';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'getPermission','GET','/api/v1/applications/{applicationId}/permissions/{permissionId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='application:view';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'listRoles','GET','/api/v1/roles');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='role:view';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='role:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'新增业务角色','role:create','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'createRole','POST','/api/v1/roles');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='role:create';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'getRole','GET','/api/v1/roles/{roleId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='role:view';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='role:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'保存角色信息和全部权限','role:update','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'updateRole','PUT','/api/v1/roles/{roleId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='role:update';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='role:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'删除未关联用户的业务角色','role:delete','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'deleteRole','DELETE','/api/v1/roles/{roleId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='role:delete';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'getDepartmentTree','GET','/api/v1/departments');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='user:view';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='user:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'新增部门','department:create','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'createDepartment','POST','/api/v1/departments');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='department:create';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='user:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'修改部门信息','department:update','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'updateDepartment','PATCH','/api/v1/departments/{departmentId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='department:update';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'listUsers','GET','/api/v1/users');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='user:view';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='user:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'新增用户','user:create','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'createUser','POST','/api/v1/users');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='user:create';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'getUser','GET','/api/v1/users/{userId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='user:view';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='user:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'修改用户、账号状态或所属部门','user:update','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'updateUser','PATCH','/api/v1/users/{userId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='user:update';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='assignment:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type)
VALUES(@app,@parent,'分配与撤销业务角色','assignment:manage','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'replaceUserBusinessRoles','PUT','/api/v1/users/{userId}/roles');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='assignment:manage';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='assignment:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'批量分配或撤销业务角色','assignment:batch','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'changeUserRolesInBatch','PATCH','/api/v1/user-role-assignments');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='assignment:batch';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'getMyPermissions','GET','/api/v1/me/permissions');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'listOperationLogs','GET','/api/v1/operation-logs');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='audit:view';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='application:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'查询应用 API 清单','api:manage','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'listApis','GET','/api/v1/applications/{applicationId}/apis');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='api:manage';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'registerApi','POST','/api/v1/applications/{applicationId}/apis');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='api:manage';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'updateApi','PATCH','/api/v1/applications/{applicationId}/apis/{apiId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='api:manage';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'deleteApi','DELETE','/api/v1/applications/{applicationId}/apis/{apiId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='api:manage';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'getPermissionCatalog','GET','/api/v1/permission-catalog');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='role:view';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'getRequestablePermissions','GET','/api/v1/me/requestable-permissions');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'listPermissionRequests','GET','/api/v1/permission-requests');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'createPermissionRequest','POST','/api/v1/permission-requests');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'getPermissionRequest','GET','/api/v1/permission-requests/{requestId}');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'withdrawPermissionRequest','POST','/api/v1/permission-requests/{requestId}/withdrawals');
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='request:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'审核权限申请并分配业务角色','request:review','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'reviewPermissionRequest','POST','/api/v1/permission-requests/{requestId}/reviews');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='request:review';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'listRoleCreationRequests','GET','/api/v1/role-creation-requests');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='roleRequest:view';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='roleRequest:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'提交角色创建申请','roleRequest:create','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'createRoleCreationRequest','POST','/api/v1/role-creation-requests');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='roleRequest:create';
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'getRoleCreationRequest','GET','/api/v1/role-creation-requests/{requestId}');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='roleRequest:view';
SET @parent=(SELECT id FROM sys_permission WHERE application_id=@app AND code='roleRequest:view');
INSERT INTO sys_permission(application_id,parent_id,name,code,type) VALUES(@app,@parent,'创建角色并通过或拒绝申请','roleRequest:review','BUTTON');
INSERT INTO sys_api(application_id,operation_id,http_method,path) VALUES(@app,'reviewRoleCreationRequest','POST','/api/v1/role-creation-requests/{requestId}/reviews');
INSERT INTO sys_api_permission(permission_id,api_id) SELECT id,LAST_INSERT_ID() FROM sys_permission WHERE application_id=@app AND code='roleRequest:review';
INSERT INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r,sys_permission p WHERE r.role_type='TOTAL_ADMIN' AND p.application_id=@app;
INSERT INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r,sys_permission p WHERE r.role_type='DEPARTMENT_ADMIN' AND p.application_id=@app AND p.code IN ('user:view','user:create','user:update','assignment:view','assignment:manage','assignment:batch','role:view','audit:view','request:view','request:review','roleRequest:view','roleRequest:create');
