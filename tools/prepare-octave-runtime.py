#!/usr/bin/env python3
"""Prepare a real GNU Octave (Termux packages) runtime for the Android app.

Downloads the Termux octave + gnuplot packages (with their runtime dependency
closure), builds a self-contained runtime per ABI, rewrites the libraries so
they can live in the APK's nativeLibraryDir, and writes:

  app/src/main/jniLibs/<abi>/*.so   (octave-cli, gnuplot, libs, .oct plugins)
  app/src/main/assets/octave-data.zip (m-files, share data, fonts, templates)

Usage: python3 tools/prepare-octave-runtime.py [--cache DIR] [aarch64 x86_64]
"""
import gzip
import hashlib
import os
import re
import shutil
import subprocess
import sys
import zipfile
from concurrent.futures import ThreadPoolExecutor

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_CACHE = os.path.join(REPO, 'build', 'octave-runtime-cache')
TERMUX = 'https://packages.termux.dev/apt/termux-main'
PREFIX = 'data/data/com.termux/files/usr'
SKIP_PKGS = {'clang', 'make', 'ghostscript', 'python', 'xorg-util-macros', 'xorgproto'}
SYSTEM_LIBS = re.compile(
    r'^(libc\.so|libm\.so|libdl\.so|liblog\.so|libandroid\.so|libOpenSLES\.so|'
    r'libstdc\+\+\.so|libEGL\.so|libGLESv?[0-9]*\.so|libmediandk\.so|libvulkan\.so|'
    r'libnativewindow\.so|libjnigraphics\.so|libaaudio\.so|libneuralnetworks\.so)$')


def run(cmd, **kw):
    r = subprocess.run(cmd, capture_output=True, text=True, **kw)
    if r.returncode != 0:
        sys.stderr.write(r.stdout[-2000:] + r.stderr[-2000:])
        raise SystemExit(f'command failed: {cmd}')
    return r.stdout


def parse_packages(cache, arch):
    path = f'{cache}/Packages-{arch}.gz'
    tmp = path + '.tmp'
    url = f'{TERMUX}/dists/stable/main/binary-{arch}/Packages.gz'
    try:
        run(['curl', '-fsSL', '--retry', '3', '-o', tmp, url])
        if os.path.exists(tmp) and os.path.getsize(tmp) > 0:
            os.replace(tmp, path)
    except SystemExit:
        # Offline: vorhandenen Cache weiterverwenden
        if not os.path.exists(path):
            raise
    finally:
        if os.path.exists(tmp):
            os.remove(tmp)
    txt = gzip.open(path, 'rt', errors='replace').read()
    pkgs = {}
    for block in txt.split('\n\n'):
        d = {}
        key = None
        for line in block.splitlines():
            if line and not line[0].isspace() and ':' in line:
                key, val = line.split(':', 1)
                d[key] = val.strip()
            elif line.startswith(' ') and key:
                d[key] += ' ' + line.strip()
        if 'Package' in d:
            pkgs[d['Package']] = d
    return pkgs


def dep_closure(roots, pkgs):
    provides = {}
    for name, d in pkgs.items():
        for prov in (d.get('Provides') or '').split(','):
            prov = prov.strip()
            if not prov:
                continue
            prov = prov.split(' ')[0].split('(')[0].split(':')[0]
            provides.setdefault(prov, []).append(name)
    out, stack = set(), list(roots)
    while stack:
        n = stack.pop()
        if n in out or n in SKIP_PKGS:
            continue
        d = pkgs.get(n)
        if not d:
            # Virtuelles Paket: alle Anbieter in die Closure aufnehmen
            for prov in provides.get(n, ()):
                stack.append(prov)
            continue
        out.add(n)
        deps = ((d.get('Depends') or '') + ',' + (d.get('Pre-Depends') or ''))
        for x in deps.split(','):
            alts = [a.strip() for a in x.split('|') if a.strip()]
            chosen = None
            for a in alts:
                name = a.split(' ')[0].split('(')[0].split(':')[0]
                if name in pkgs or name in provides:
                    chosen = name
                    break
            if chosen:
                stack.append(chosen)
    return out


def valid_deb(path, meta):
    if not os.path.isfile(path) or os.path.getsize(path) < 1000:
        return False
    with open(path, 'rb') as fh:
        if fh.read(8) != b'!<arch>\n':
            return False
    expected = (meta.get('SHA256') or '').lower()
    if expected:
        h = hashlib.sha256()
        with open(path, 'rb') as fh:
            for chunk in iter(lambda: fh.read(1 << 20), b''):
                h.update(chunk)
        return h.hexdigest() == expected
    return True


def fetch_and_extract(cache, arch):
    pkgs = parse_packages(cache, arch)
    # termux-licenses liefert die Ziele der Copyright-Symlinks (share/LICENSES)
    names = dep_closure(['octave', 'gnuplot', 'termux-licenses'], pkgs)
    debdir = f'{cache}/debs-{arch}'
    os.makedirs(debdir, exist_ok=True)

    def dl(n):
        out = f'{debdir}/{n}.deb'
        if valid_deb(out, pkgs[n]):
            return n
        tmp = out + '.tmp'
        url = f'{TERMUX}/{pkgs[n]["Filename"]}'
        run(['curl', '-fsSL', '--retry', '3', '-o', tmp, url])
        if not valid_deb(tmp, pkgs[n]):
            if os.path.exists(tmp):
                os.remove(tmp)
            raise SystemExit(f'invalid or incomplete package: {url}')
        os.replace(tmp, out)
        return n

    with ThreadPoolExecutor(6) as ex:
        list(ex.map(dl, sorted(names)))

    stg = f'{cache}/stg-{arch}'
    manifest_path = f'{cache}/stg-{arch}.manifest'
    manifest = '\n'.join(f'{n} {pkgs[n]["Filename"]}' for n in sorted(names))
    done = (os.path.exists(stg) and os.path.isfile(manifest_path)
            and open(manifest_path).read() == manifest)
    if not done:
        if os.path.exists(stg):
            shutil.rmtree(stg)
        os.makedirs(stg)
        for n in sorted(names):
            subprocess.run(['dpkg-deb', '-x', f'{debdir}/{n}.deb', stg], check=True)
        with open(manifest_path, 'w') as mf:
            mf.write(manifest)
    return f'{stg}/{PREFIX}'


def elf_dyn(fp):
    out = run(['readelf', '-d', fp])
    so = re.search(r'\(SONAME\).*\[(.+?)\]', out)
    return (so.group(1) if so else None), re.findall(r'\(NEEDED\).*\[(.+?)\]', out)


def build_runtime(cache, arch):
    root = fetch_and_extract(cache, arch)
    # Gather all ELF files in lib/, octave oct dirs and bin/
    info = {}
    for sub in ['lib', 'lib/octave/11.3.0', 'lib/octave/11.3.0/oct', 'bin']:
        p = os.path.join(root, sub)
        if not os.path.isdir(p):
            continue
        for dp, _dn, files in os.walk(p):
            for f in files:
                fp = os.path.join(dp, f)
                if os.path.islink(fp):
                    fp = os.path.realpath(fp)
                if not os.path.isfile(fp):
                    continue
                with open(fp, 'rb') as fh:
                    if fh.read(4) != b'\x7fELF':
                        continue
                rel = os.path.relpath(fp, root)
                if rel in info:
                    continue
                so, needed = elf_dyn(fp)
                info[rel] = {'soname': so, 'needed': needed}

    smap = {}
    for rel, i in info.items():
        smap.setdefault(i['soname'] or os.path.basename(rel), []).append(rel)

    roots = ['bin/octave-cli-11.3.0', 'bin/gnuplot',
             'lib/octave/11.3.0/liboctinterp.so', 'lib/octave/11.3.0/liboctave.so',
             'lib/octave/11.3.0/liboctmex.so'] + [r for r in info if r.endswith('.oct')]
    seen, missing, q = set(), set(), list(roots)
    while q:
        rel = q.pop()
        if rel in seen or rel not in info:
            continue
        seen.add(rel)
        for n in info[rel]['needed']:
            if n in smap:
                q += smap[n]
            elif not SYSTEM_LIBS.match(n):
                missing.add(n)
    if missing:
        raise SystemExit(f'unresolved libraries for {arch}: {sorted(missing)}')

    # Real files (dedupe symlinks)
    real = {}
    for rel in seen:
        rp = os.path.realpath(os.path.join(root, rel))
        real.setdefault(rp, (info[rel]['soname'] or os.path.basename(rel), rel))

    # Keep the original library names (DT_NEEDED matches the file name,
    # resolved through LD_LIBRARY_PATH=nativeLibraryDir).  Only the
    # executables and .oct plugins need APK-compatible names.
    def lib_name(old):
        if old.startswith('lib') and old.endswith('.so') and old.count('.') == 1:
            return old
        return 'lib' + old[3:].replace('.', '_').replace('-', '_') + '.so'

    mapping = {}
    outputs = {}  # final name -> (src path, kind, orig name)
    for rp, (name, rel) in real.items():
        if rel.endswith('.oct'):
            stem = os.path.basename(rel)[:-4]
            final = 'liboct_' + stem + '.so'
            outputs[final] = (rp, 'oct', stem)
        elif rel == 'bin/octave-cli-11.3.0':
            outputs['liboctavecli.so'] = (rp, 'bin', 'octave-cli')
        elif rel == 'bin/gnuplot':
            outputs['libgnuplotbin.so'] = (rp, 'bin', 'gnuplot')
        else:
            final = lib_name(name)
            if final != name:
                mapping[name] = final
            outputs[final] = (rp, 'lib', name)

    abi = 'arm64-v8a' if arch == 'aarch64' else 'x86_64'
    jni = f'{REPO}/app/src/main/jniLibs/{abi}'
    if os.path.exists(jni):
        shutil.rmtree(jni)
    os.makedirs(jni)
    for final, (rp, kind, orig) in outputs.items():
        dst = f'{jni}/{final}'
        shutil.copy2(rp, dst)
        os.chmod(dst, 0o755)

    # Android only extracts files named lib*.so from lib/<abi>/.
    # Versioned libraries are shipped under a sanitized name; the app restores
    # the original SONAME filenames as symlinks in filesDir (LD_LIBRARY_PATH).
    alias_path = f'{REPO}/app/src/main/assets/octave-aliases-{abi}.txt'
    with open(alias_path, 'w') as f:
        for old, new in sorted(mapping.items()):
            f.write(f'{old}={new}\n')
    print(f'{arch}: {len(mapping)} renamed libs, aliases -> {os.path.basename(alias_path)}')

    # --- data archive -----------------------------------------------------
    oct_home = f'{cache}/stage-{arch}/octave'
    if os.path.exists(oct_home):
        shutil.rmtree(oct_home)
    os.makedirs(f'{oct_home}/etc/fonts')
    os.makedirs(f'{oct_home}/share')
    os.makedirs(f'{oct_home}/lib/octave/11.3.0')

    shutil.copytree(f'{root}/share/octave', f'{oct_home}/share/octave')
    for drop in ['11.3.0/doc', '11.3.0/etc/tests', '11.3.0/etc/doc-cache']:
        shutil.rmtree(f'{oct_home}/share/octave/{drop}', ignore_errors=True)
    for d in ['share/gnuplot', 'share/terminfo']:
        shutil.copytree(f'{root}/{d}', f'{oct_home}/{d}')
    # trim fonts to the ones used for plots
    os.makedirs(f'{oct_home}/share/fonts/TTF')
    for f in ['DejaVuSans.ttf', 'DejaVuSans-Bold.ttf', 'DejaVuSansMono.ttf', 'DejaVuSerif.ttf']:
        shutil.copy2(f'{root}/share/fonts/TTF/{f}', f'{oct_home}/share/fonts/TTF/{f}')

    # PKG_ADD template: autoload entries point into nativeLibraryDir
    triples = [d for d in os.listdir(f'{root}/lib/octave/11.3.0/oct')
               if os.path.isdir(f'{root}/lib/octave/11.3.0/oct/{d}')]
    triple = triples[0]
    pkg_add = open(f'{root}/lib/octave/11.3.0/oct/{triple}/PKG_ADD').read()
    # drop fltk registration line (no fltk)
    pkg_add = re.sub(r'^autoload \("__fltk_check__".*$', '', pkg_add, flags=re.M)
    pkg_add = re.sub(r'^if \(__have_feature__ \("FLTK"\).*$', '', pkg_add, flags=re.M)
    pkg_add = re.sub(r'"([A-Za-z0-9_]+)\.oct"',
                     lambda m: f'"@OCTAVE_HOME@/lib/octave/11.3.0/oct/@TRIPLE@/{m.group(1)}.oct"', pkg_add)
    oct_names = sorted(kind_stem for _f, (rp, kind, kind_stem) in outputs.items() if kind == 'oct')
    with open(f'{REPO}/app/src/main/assets/octave-octfiles.txt', 'w') as f:
        f.write('\n'.join(oct_names) + '\n')
    for t in ('aarch64-unknown-linux-android', 'x86_64-pc-linux-android'):
        pkg_dir = f'{oct_home}/lib/octave/11.3.0/oct/{t}'
        os.makedirs(pkg_dir, exist_ok=True)
        open(f'{pkg_dir}/PKG_ADD.template', 'w').write(pkg_add)

    # fonts.conf template
    open(f'{oct_home}/etc/fonts/fonts.conf.template', 'w').write(
        '<?xml version="1.0"?>\n<!DOCTYPE fontconfig SYSTEM "urn:fontconfig:fonts.dtd">\n'
        '<fontconfig>\n'
        '  <dir>@OCTAVE_HOME@/share/fonts/TTF</dir>\n'
        '  <dir>/system/fonts</dir>\n'
        '  <cachedir>@CACHE_DIR@/fontconfig</cachedir>\n'
        '</fontconfig>\n')

    # license (GPLv3) + termux copyright notice
    for src, dst, fallback in [
            ('/usr/share/common-licenses/GPL-3', 'COPYING.txt', f'{REPO}/LICENSE'),
            (f'{root}/share/doc/octave/copyright', 'OCTAVE-COPYRIGHT.txt', None)]:
        if not os.path.exists(src) and fallback and os.path.exists(fallback):
            src = fallback
        if not os.path.exists(src):
            raise SystemExit(f'license file missing: {src}')
        shutil.copy2(src, f'{oct_home}/{dst}')

    zpath = f'{REPO}/app/src/main/assets/octave-data.zip'
    os.makedirs(os.path.dirname(zpath), exist_ok=True)
    with zipfile.ZipFile(zpath, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for dp, _dn, files in os.walk(oct_home):
            for f in files:
                fp = os.path.join(dp, f)
                z.write(fp, os.path.relpath(fp, oct_home))

    lib_mb = sum(os.path.getsize(os.path.join(jni, f)) for f in os.listdir(jni)) / 1e6
    print(f'{arch}: {len(outputs)} ELF files, libs {lib_mb:.1f} MB, '
          f'data zip {os.path.getsize(zpath)/1e6:.1f} MB, oct triple {triple}')


def main():
    cache = DEFAULT_CACHE
    args = sys.argv[1:]
    abis = []
    i = 0
    while i < len(args):
        if args[i] == '--cache':
            cache = args[i + 1]; i += 2
        else:
            abis.append(args[i]); i += 1
    os.makedirs(cache, exist_ok=True)
    for a in abis or ['aarch64', 'x86_64']:
        build_runtime(cache, a)


if __name__ == '__main__':
    main()
