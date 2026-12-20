"""Regenerate the department Draw.io files, checking the source references first.

Each @method starts one use case. The second line lists name:Class lifelines
in display order. *Class is a static receiver. Two spaces enter a nested call.
opt, loop, alt/else keep the current sender. ! denotes an uncaught exception.
note describes a local calculation without adding a numbered call.
"""
from functools import lru_cache
from html import unescape
import re

import domain
import sequences
from draw import CASES, JAVA, SERVICE, STYLES, OUT


@lru_cache(maxsize=None)
def source(mode,cls):
    cls=cls.lstrip('*')
    paths=[file for directory in (SERVICE/mode.lower(), SERVICE/'port', JAVA/'infrastructure')
           for file in directory.rglob(cls+'.java')]
    if len(paths)>1:
        paths=[path for path in paths if mode.lower() in path.parts]
    assert len(paths)==1,(mode,cls,paths)
    return paths[0].read_text(encoding='utf-8-sig')


def arguments(text):
    """Split arguments without splitting generic types or nested calls."""
    if not text.strip():
        return []
    parts=[]
    start=depth=0
    for i,ch in enumerate(text):
        if ch in '(<':
            depth+=1
        elif ch in ')>':
            depth-=1
        elif ch==',' and depth==0:
            parts.append(text[start:i].strip())
            start=i+1
    parts.append(text[start:].strip())
    return parts


@lru_cache(maxsize=None)
def methods(mode,cls,name,arity):
    """Keep overloads with the indicated argument count."""
    src=source(mode,cls)
    matches=[]
    pattern=r'^([ \t]+)(\w[\w<>, .\[\]]*?)\s+'+name+r'\s*\(([^(){};]*)\)\s*([;{])'
    for match in re.finditer(pattern,src,re.M):
        indent,head,params,opening=match.groups()
        parameters=arguments(params)
        if head in ('return','new') or len(parameters)!=arity:
            continue
        assert ('static' in head.split())==cls.startswith('*'), (mode,cls,name)
        body=''
        if opening=='{':
            # Method closing braces here align with their declaration.
            body=src[match.end():].partition('\n'+indent+'}')[0]
        matches.append((head,parameters,body))
    assert matches, (mode,cls,name,arity)
    return matches


def direct_calls(steps):
    for node in steps:
        if node.who in ('!', 'note'):
            assert not node.children
        elif node.who in sequences.KINDS:
            yield from direct_calls(node.children)
        else:
            yield node


def check_tree(mode,lanes,steps,callers=None):
    for node in direct_calls(steps):
        cls=lanes[node.who]
        name,raw=re.fullmatch(r'(?:\w+ = )?(\w+)\((.*)\)',node.label).groups()
        if callers is not None:
            # All direct calls must fit the same overload, including method references.
            call=re.compile(r'\b'+name+r'\s*\(|::'+name+r'\b')
            callers=[body for body in callers if call.search(body)]
            assert callers, (mode,cls,node.label)
        # Lombok accessors and inherited JPA methods have no local body.
        if cls=='DepartmentEntity':
            assert not node.children and name in ('setName','setParentId','getParentId')
            assert len(arguments(raw))==int(name.startswith('set'))
            continue
        if cls.endswith('JpaRepository') and name in ('save','findById','delete','findAll'):
            assert len(arguments(raw)) == (0 if name == 'findAll' else 1)
            assert not node.children, (cls,node.label)
            continue
        targets=methods(mode,cls,name,len(arguments(raw)))
        check_tree(mode,lanes,node.children,[body for _,_,body in targets])


def check_sequences():
    for mode in STYLES:
        data=sequences.load(mode)
        for name,_,result in CASES:
            _,lanes,steps=data[name]
            # Match the public parameter names on both sides of the use-case contract.
            arity=len(arguments(steps[0].label[len(name)+1:-1]))
            for cls in ('DepartmentUseCase',lanes['s']):
                (head,parameters,_),=methods(mode,cls,name,arity)
                assert head.split()[-1]==result and (cls=='DepartmentUseCase' or 'public' in head.split()), (cls,name)
                params=[param.split()[-1] for param in parameters]
                expected=f"{name}({', '.join(params)})"
                assert steps[0].label==expected, (mode,cls,steps[0].label,expected)
            check_tree(mode,lanes,steps)


def check_classes(pages):
    """Check displayed members, visibility, factories and realization arrows against Java."""
    for page in pages:
        for name in page.classes:
            java = source(page.mode, name)
            for cell in page.root.findall(f"mxCell[@parent='{name}']"):
                label = unescape(cell.get('value', ''))
                if label.startswith('«interface»'):
                    assert 'interface ' + name in java, name
                if cell.get('id', '').startswith(name + '-a'):
                    field, kind = label[2:].split(' : ')
                    declaration = re.escape(f'{kind} {field}')
                    assert re.search(rf'^  private (?:final )?{declaration}(?: = [^;]+)?;', java, re.M), label
                if not cell.get('id', '').startswith(name + '-m'):
                    continue
                static = label.startswith('<u>')
                op, result = label.removeprefix('<u>').removesuffix('</u>').split(' : ')
                method = op[2:-2]
                if name == 'DepartmentDependencies':
                    assert f'{result} {method}' in java, label
                    continue
                visibility = {'+': 'public ', '-': 'private ', '~': ''}[op[0]]
                if 'interface ' + name in java:
                    visibility = ''
                prefix = visibility + ('static ' if static else '') + result
                assert re.search(r'^  ' + re.escape(f'{prefix} {method}('), java, re.M), (name, label)
        for edge in page.root.findall("mxCell[@edge='1']"):
            if 'endArrow=block;' in edge.get('style'):
                assert 'implements ' + edge.get('target') in source(page.mode, edge.get('source'))


def check_links():
    readme=OUT/'README.md'
    for link in re.findall(r'\]\(([^)]+)\)',readme.read_text(encoding='utf-8-sig')):
        path,_,anchor=link.partition('#')
        dest=(OUT/path).resolve()
        assert dest.exists(),link
        if anchor and anchor.startswith('L'):
            assert 0<int(anchor[1:])<=len(dest.read_text(encoding='utf-8-sig').splitlines()),link


if __name__=='__main__':
    if not __debug__:
        raise RuntimeError('Run without -O to enable diagram validation.')
    check_sequences()
    domain.build(check_classes)
    sequences.build()
    check_links()
    print('Verified department use-case names, message references, layouts and documentation links.')
