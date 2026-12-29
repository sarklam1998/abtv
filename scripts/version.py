#!/usr/bin/env python3
"""Operate on release names independently of Android build numbers."""
import argparse
import re
from pathlib import Path

root = Path(__file__).resolve().parents[1]


def validate(value):
    if not re.fullmatch(r'[0-9]\.[0-9]\.[0-9]', value) or value == '0.0.0':
        raise ValueError("版本号应为 0.0.1 至 9.9.9")
    return value


def successor(value):
    number = int(validate(value).replace('.', '')) + 1
    if number > 999:
        raise ValueError("已达到 9.9.9，请先确认新版本规则")
    return '.'.join(f'{number:03d}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('command', choices=['show', 'next', 'bump', 'check-tag'])
    parser.add_argument('tag', nargs='?')
    args = parser.parse_args()
    path = root / 'VERSION'
    current = validate(path.read_text().strip())
    if args.command == 'check-tag' and args.tag != 'v' + current:
        parser.error('标签必须为 v' + current)
    if args.command in ('next', 'bump'):
        new = successor(current)
        if args.command == 'bump':
            doc = root / 'README.md'
            doc.write_text(doc.read_text()
                           .replace(f'abtv {current}', f'abtv {new}')
                           .replace(f'abtv-{current}-', f'abtv-{new}-')
                           .replace(f'v{current}', f'v{new}'))
            path.write_text(new + '\n')
        current = new
    print(current)
