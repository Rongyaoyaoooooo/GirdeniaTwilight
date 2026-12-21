"""Adapt the v81 save dispatcher in the build tree. 0..2 are saves, 4 is title."""
from pathlib import Path
import sys
src, dst = map(Path,sys.argv[1:])
code = src.read_text()
def patch(old,new):
    global code
    if code.count(old)!=1:
        raise ValueError('Unsupported save dispatcher at '+old)
    code=code.replace(old,new)

# Both the touch hit-test and its buffered result can select the empty
# former controller button. Ignore that hit before the confirmation test.
patch('L_02A0B0FC: ;','L_02A0B0FC: ; if(c->r[28]==3)c->r[28]=255;')
patch('L_02A0B328: ;','L_02A0B328: ; if(c->r[28]==3)c->r[28]=255;')
# Normal movement and the repeat path during the focus animation.
patch('c->r[10] + 0x00000001u; /* 02A0B5BC:', '4; /* 02A0B5BC:')
patch('c->r[7] + 0x00000001u; /* 02A0B7DC:', '(c->r[7]==2?4:c->r[7]+1); /* 02A0B7DC:')
for address in ('02A0B60C','02A0B7EC'):
    patch('f_02A1ADE8(c); /* '+address, 'c->r[3]=0; /* '+address)
patch('c->r[0] = ld8(c->r[31] + 0x00000246u); /* 02A030C4:', '''extern void dds_save_cursor(unsigned,unsigned,unsigned);
    dds_save_cursor(ld8(c->r[31]+0x68),ld8(c->r[31]+0x246),ld8(c->r[31]+0x24a));
    c->r[0] = ld8(c->r[31] + 0x00000246u); /* 02A030C4:''')
dst.write_text(code)
