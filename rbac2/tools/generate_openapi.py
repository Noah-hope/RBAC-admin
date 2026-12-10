#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
从 RBAC2 的 OpenAPI YAML 文档生成 Apifox 可导入的 JSON 格式
"""

import json
import yaml
from pathlib import Path

def main():
    yaml_path = Path("D:/NoahProject/rbac-admin/docs/03-api/RBAC2-api.yaml")
    json_path = Path("D:/NoahProject/rbac-admin/docs/03-api/RBAC2-Apifox-导出.json")

    with open(yaml_path, 'r', encoding='utf-8') as f:
        spec = yaml.safe_load(f)

    # 确保有 components.schemas
    if 'components' not in spec:
        spec['components'] = {}
    if 'schemas' not in spec['components']:
        spec['components']['schemas'] = {}

    # 确保有 securitySchemes
    if 'securitySchemes' not in spec['components'].get('securitySchemes', {}):
        if 'securitySchemes' not in spec['components']:
            spec['components']['securitySchemes'] = {}
        spec['components']['securitySchemes']['BearerAuth'] = {
            "type": "http",
            "scheme": "bearer",
            "bearerFormat": "JWT"
        }

    # 写入 JSON 格式（带缩进）
    with open(json_path, 'w', encoding='utf-8') as f:
        json.dump(spec, f, ensure_ascii=False, indent=2)

    print(f"已生成: {json_path}")
    print(f"路径数量: {len(spec.get('paths', {}))}")

if __name__ == '__main__':
    main()
