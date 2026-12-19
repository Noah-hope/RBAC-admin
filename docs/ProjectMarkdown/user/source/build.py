"""Regenerate the user Draw.io files, checking the source references first.

Each @method starts one use case. The second line lists name:Class lifelines
in display order. *Class is a static receiver. Two spaces enter a nested call.
opt, loop, alt/else keep the current sender. ! denotes an uncaught exception.
"""
from functools import lru_cache
from pathlib import Path
import re

import domain
import sequences
from draw import CASES, JAVA, SERVICE, STYLES, OUT


@lru_cache(maxsize=None)
def source(mode,cls):
    cls=cls.lstrip('*')
    # AssociatedApi is a nested record, not a separate compilation unit.
    if cls=='AssociatedApi':
        cls='PermissionGrantResult'
    paths=[file for directory in (SERVICE/mode.lower(), SERVICE/'port', JAVA/'infrastructure')
           for file in directory.rglob(cls+'.java')]
    assert len(paths)==1,(mode,cls,paths)
    return paths[0].read_text(encoding='utf-8-sig')


def check_tree(mode,lanes,steps,parent='obj'):
    for node in steps:
        if node.who=='!':
            assert not node.children
            continue
        if node.who in sequences.KINDS:
            check_tree(mode,lanes,node.children,parent)
            continue
        cls=lanes[node.who]
        name=re.search(r'(\w+)\(',node.label)[1]
        src=source(mode,'UserUseCase' if parent=='obj' else lanes[parent])
        # Check the calling class too, including Java method references.
        assert re.search(r'\b'+name+r'\s*\(|::'+name+r'\b',src),(mode,lanes[parent],name)
        if cls!='Set':
            target=source(mode,cls)
            if cls.startswith('*'):
                assert re.search(r'\bstatic\s+[^;{}]*?\b'+name+r'\s*\(',target), (cls,name)
            elif not cls.endswith('JpaRepository') and cls not in ('UserEntity','AssociatedApi','PermissionGrantResult'):
                assert re.search(r'\b'+name+r'\s*\(',target), (cls,name)
        check_tree(mode,lanes,node.children,node.who)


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
    for mode in STYLES:
        data=sequences.load(mode)
        for name,_,result in CASES:
            _,lanes,steps=data[name]
            assert re.search(r'\bpublic\s+'+re.escape(result)+r'\s+'+name+r'\s*\(',
                             source(mode,lanes['s'])), (mode,name)
            check_tree(mode,lanes,steps)
    domain.build()
    sequences.build()
    check_links()
    print('Verified user use-case names, message references, layouts and documentation links.')
