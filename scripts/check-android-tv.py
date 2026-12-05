#!/usr/bin/env python3
"""Check the packaged TV entry and, optionally, D-pad behavior on an Android TV AVD."""

import argparse
import re
import struct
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
    parser.add_argument('--with-styles', action='store_true', help='test real screen colours and the remote appearance controls on a default-dark TV AVD')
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

    def backdrop():
        # Sample only the overscan margin, outside the UI and focus treatment.
        frame = subprocess.check_output(['adb', '-s', args.serial, 'exec-out', 'screencap'])
        width, height, pixel_format = struct.unpack_from('<3I', frame)
        header_bytes = len(frame) - width * height * 4
        assert pixel_format in (1, 2) and header_bytes in (12, 16), 'Expected an RGBA/RGBX screencap'

        def pixel(y):
            start = header_bytes + (y * width + 5) * 4
            return tuple(frame[start:start + 3])

        return pixel(height // 16), pixel(height * 15 // 16)

    assert 'feature:android.software.leanback' in adb('shell', 'pm', 'list', 'features'), 'Not a TV AVD'
    adb('install', '-r', '-g', args.apk)
    resolve = adb('shell', 'cmd', 'package', 'resolve-activity', '--brief', '-a', 'android.intent.action.MAIN', '-c', TV, PACKAGE)
    assert ACTIVITY in resolve, resolve
    adb('shell', 'am', 'force-stop', PACKAGE)
    adb('shell', 'am', 'start', '-W', '-a', 'android.intent.action.MAIN', '-c', TV, '-n', ACTIVITY)
    try:
        expect('Library', 'Search', 'Now playing', focused='Library')
        if args.with_styles:
            _, bottom = backdrop()
            assert bottom == (21, 18, 15), f'Notebook must use mobile warm paper, got {bottom}'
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
        if args.with_styles:
            key('KEYCODE_BACK')
            expect('Library', focused='Library')
            key(*(['KEYCODE_DPAD_DOWN'] * 4), 'KEYCODE_DPAD_CENTER')
            expect('Style')
            key('KEYCODE_DPAD_DOWN')
            expect('Notebook', focused='Notebook')
            key('KEYCODE_DPAD_DOWN', 'KEYCODE_DPAD_CENTER')
            expect('Cover', focused='Cover')
            time.sleep(0.9)
            top, bottom = backdrop()
            assert sum(top) > sum(bottom) + 60, f'Cover must fade from a tinted glow to paper: {top}, {bottom}'
            if args.with_test_tracks:
                key('KEYCODE_BACK')
                expect('Library', focused='Library')
                key('KEYCODE_DPAD_DOWN', 'KEYCODE_DPAD_DOWN', 'KEYCODE_DPAD_CENTER')
                expect('TV-DPAD-09', 'Play', focused='Play')
                key('KEYCODE_DPAD_CENTER')
                expect('TV-DPAD-09', 'Pause', focused='Pause')
                key('KEYCODE_DPAD_CENTER')
                expect('TV-DPAD-09', 'Play', focused='Play')
                key('KEYCODE_BACK')
                expect('Library', focused='Library')
                key(*(['KEYCODE_DPAD_DOWN'] * 4), 'KEYCODE_DPAD_CENTER')
                expect('Style')
                key(*(['KEYCODE_DPAD_DOWN'] * 3), 'KEYCODE_DPAD_CENTER')
            else:
                key('KEYCODE_DPAD_DOWN', 'KEYCODE_DPAD_CENTER')
            expect('Console', focused='Console')
            assert backdrop() == ((11, 13, 12),) * 2, 'Console must use mobile green-black paper'
            key(*(['KEYCODE_DPAD_DOWN'] * 3))
            expect('Dark', focused='Dark')
            key('KEYCODE_DPAD_DOWN', 'KEYCODE_DPAD_CENTER')
            expect('AMOLED black', focused='AMOLED black')
            assert backdrop() == ((0, 0, 0),) * 2, 'AMOLED must use pure black paper in Console'
            key('KEYCODE_DPAD_DOWN', 'KEYCODE_DPAD_CENTER')
            expect('Light', focused='Light')
            assert backdrop() == ((243, 245, 241),) * 2, 'Light Console must use pale grey-green paper'
            key('KEYCODE_DPAD_UP', 'KEYCODE_DPAD_UP', 'KEYCODE_DPAD_CENTER', *(['KEYCODE_DPAD_UP'] * 5), 'KEYCODE_DPAD_CENTER')
            expect('Notebook', focused='Notebook')
            assert backdrop() == ((21, 18, 15),) * 2, 'Style/theme changes must return to the Notebook palette'
            print('TV appearance: Notebook, Cover gradient, Console, AMOLED, Light; D-pad focus preserved')
    finally:
        adb('shell', 'rm', '-f', '/sdcard/palimpsest-tv-smoke.xml')


if __name__ == '__main__':
    main()
