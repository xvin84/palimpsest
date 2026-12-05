#!/usr/bin/env python3
"""Check the packaged TV entry and, optionally, D-pad behavior on an Android TV AVD."""

import argparse
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = 'dev.xvin.palimpsest'
ACTIVITY = f'{PACKAGE}/.MainActivity'
TV = 'android.intent.category.LEANBACK_LAUNCHER'
PHONE = 'android.intent.category.LAUNCHER'


def run(*args):
    return subprocess.check_output(args, text=True, stderr=subprocess.STDOUT)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk')
    parser.add_argument('--aapt', default='aapt')
    parser.add_argument('--serial', help='also install and test on this disposable English Android TV AVD')
    parser.add_argument('--with-test-tracks', action='store_true', help='test with 20 local tracks titled TV-DPAD-01 … TV-DPAD-20')
    args = parser.parse_args()

    manifest = run(args.aapt, 'dump', 'xmltree', args.apk, 'AndroidManifest.xml')
    for feature in ('android.software.leanback', 'android.hardware.touchscreen', 'android.hardware.wifi'):
        assert re.search(fr'E: uses-feature[^\n]*\n[^\n]*"{re.escape(feature)}"[^\n]*\n[^\n]*android:required[^\n]*0x0\b', manifest), feature
    app, activities = manifest.split('E: application', 1)[1].split('E: activity', 1)
    assert 'android:banner' in app, 'Missing TV banner'
    assert TV in activities.split('E: activity-alias', 1)[0], 'Missing TV launcher on MainActivity'
    assert PHONE in activities.split('E: activity-alias', 1)[1], 'Missing phone launcher alias'
    print('Packaged manifest: TV launcher, TV banner, optional Leanback/touchscreen/Wi-Fi, phone launcher')
    if not args.serial:
        return

    def adb(*command):
        return run('adb', '-s', args.serial, *command)

    def key(*buttons):
        adb('shell', 'input', 'keyevent', *buttons)

    def expect(*labels, focused=None):
        texts: set[str] = set()
        active: set[str] = set()
        for _ in range(5):
            adb('shell', 'uiautomator', 'dump', '/sdcard/palimpsest-tv-smoke.xml')
            nodes = list(ET.fromstring(adb('shell', 'cat', '/sdcard/palimpsest-tv-smoke.xml')).iter('node'))
            texts = {node.get('text', '') for node in nodes}
            active = {
                child.get('text', '') for node in nodes if node.get('focused') == 'true'
                for child in node.iter('node')
            } - {''}
            if set(labels) <= texts and (focused is None or focused in active):
                return
            time.sleep(0.5)
        raise AssertionError(f'Expected {labels}; focus={focused!r}, got {sorted(texts)}, focus={active}')

    assert 'feature:android.software.leanback' in adb('shell', 'pm', 'list', 'features'), 'Not a TV AVD'
    adb('install', '-r', '-g', args.apk)
    resolve = adb('shell', 'cmd', 'package', 'resolve-activity', '--brief', '-a', 'android.intent.action.MAIN', '-c', TV, PACKAGE)
    assert ACTIVITY in resolve, resolve
    adb('shell', 'am', 'force-stop', PACKAGE)
    adb('shell', 'am', 'start', '-W', '-a', 'android.intent.action.MAIN', '-c', TV, '-n', ACTIVITY)
    try:
        expect('Library', 'Search', 'Now playing', focused='Library')
        key('KEYCODE_DPAD_DOWN', 'KEYCODE_DPAD_CENTER')
        expect('Search online', focused='Search online')
        key('KEYCODE_DPAD_LEFT')
        expect('Search online', focused='Search')
        key('KEYCODE_DPAD_RIGHT')
        expect('Search online', focused='Search online')
        key('KEYCODE_BACK')
        expect('Library', focused='Library')
        if args.with_test_tracks:
            expect('TV-DPAD-01', focused='Library')
            key('KEYCODE_DPAD_RIGHT', *(['KEYCODE_DPAD_DOWN'] * 8))
            expect('TV-DPAD-09', focused='TV-DPAD-09')
            key('KEYCODE_DPAD_LEFT')
            expect('Library', focused='Library')
            key('KEYCODE_DPAD_RIGHT')
            expect('TV-DPAD-09', focused='TV-DPAD-09')
            key('KEYCODE_DPAD_CENTER')
            expect('TV-DPAD-09', 'Pause', focused='Pause')
            key('KEYCODE_DPAD_CENTER')
            expect('TV-DPAD-09', 'Play', focused='Play')
            expect('Music videos')
            key('KEYCODE_DPAD_DOWN', 'KEYCODE_DPAD_DOWN')
            expect('Music videos', focused='Music videos')
            key('KEYCODE_DPAD_CENTER')
            expect('Companion clip')
            key('KEYCODE_BACK')
            expect('TV-DPAD-09', 'Play', focused='Music videos')
            print('TV remote: initial focus, Search, Back, library scrolling, focus restoration, play/pause and clip editor')
        else:
            key('KEYCODE_DPAD_DOWN', 'KEYCODE_DPAD_DOWN', 'KEYCODE_DPAD_CENTER')
            expect('Now playing', 'Nothing playing', focused='Now playing')
            print('TV remote: initial focus, Search, Back, empty player')
    finally:
        adb('shell', 'rm', '-f', '/sdcard/palimpsest-tv-smoke.xml')


if __name__ == '__main__':
    main()
