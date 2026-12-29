#!/usr/bin/env python3
"""Extract just the reviewed section matching the current release tag."""
import re
from version import root, validate

tag = 'v' + validate((root / 'VERSION').read_text().strip())
sections = re.split(r'^## (\S+)\s*$', (root / 'CHANGELOG.md').read_text(), flags=re.M)
matches = [body.strip() for key, body in zip(sections[1::2], sections[2::2]) if key == tag]
if len(matches) != 1 or not matches[0]:
    raise SystemExit('CHANGELOG.md 需要唯一且非空的 ' + tag + ' 章节')
print(matches[0])
