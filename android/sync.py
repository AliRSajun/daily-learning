"""Copies ../index.html into the Android app, swapping the web font for the bundled one."""
import pathlib,re
here=pathlib.Path(__file__).parent; s=(here.parent/'index.html').read_text()
ext='unicode-range:U+0100-02FF,U+1E00-1EFF;'
css=''.join("@font-face{font-family:'Atkinson Hyperlegible';font-weight:%s;src:url(atkinson-hyperlegible-%s-%s-normal.woff2) format('woff2');%s}\n"%(w,x,w,ext if x!='latin' else '') for w in (400,700) for x in ('latin','latin-ext'))
s,n=re.subn(r'<link rel="stylesheet" href="https://fonts[^>]+>\n<style>',lambda m:'<style>\n'+css,s); assert n==1
(here/'app/src/main/assets/index.html').write_text(s)
