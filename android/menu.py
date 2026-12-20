"""Patch a build-local copy of the v81 file-select translation unit."""
import sys
from pathlib import Path
source, output = map(Path, sys.argv[1:])
code = source.read_text()
def replace(old, new):
    global code
    if code.count(old)!=1:
        raise ValueError("Unexpected v81 file-select code at "+old)
    code=code.replace(old,new)

# After initialization choose the same pad ID as the GamePad confirmation
# handler, then enter state zero as its exit animation normally does.
replace("L_0293BF98: ;", """L_0293BF98: ;
    f_02008FB8(c);
    c->r[4] = 3;
    f_02008990(c);
    st8(c->r[31]+0x479,0);
    st8(c->r[31]+0x2D4,0);
    st8(c->r[31]+0x2D2,0);
""")
# B exits file select directly. Limit both pad and touch to three saves.
replace("c->r[11] = ld8(c->r[31] + 0x00000480u); /* 0294220C:", "c->r[11] = 1; /* 0294220C:")
replace("0x0003u); /* 02942448:", "0x0002u); /* 02942448:")
replace("L_029422F8: ;", "L_029422F8: ; if(c->r[28]>=3) c->r[28]=255;")
# The original dispatcher owns both cursor movement and touch selection.
replace("L_0293C72C: ;", '''L_0293C72C: ;
    extern void dds_file_cursor(unsigned, unsigned);
    dds_file_cursor(ld8(c->r[31]+0x2c6),ld8(c->r[31]+0x2d2));''')
# Settle the original focus animation before the next paint. State 4
# is the row transition only. Never dispatch confirm/delete here and
# never read another D-pad event while finishing that transition.
replace('/* 0293C758: 4E800421 */','''/* 0293C758: 4E800421 */
    if(ld8(c->r[31]+0x2d2)==4)dds_focus_wait=5;
    for(unsigned n=0;n<8 && ld8(c->r[31]+0x2d2)==4;n++){
        c->r[3]=c->r[31];
        c->lr=0x0293C75C;
        f_029424DC(c);
    }
    dds_file_cursor(ld8(c->r[31]+0x2c6),ld8(c->r[31]+0x2d2));''')
replace('f_02A1AF48(c); /* 02942508:', 'c->r[3]=0; /* 02942508:')
replace('f_02A1AFF8(c); /* 0294264C:', 'c->r[3]=0; /* 0294264C:')
# Retain the original row-change debounce so the release of the same
# touch cannot also confirm the just-focused save.
replace("void f_02941FFC(Cpu* __restrict c) {", """void f_02941FFC(Cpu* __restrict c) {
    if(dds_focus_wait){--dds_focus_wait;return;}""")
code="static unsigned dds_focus_wait;\n"+code
output.write_text(code)
