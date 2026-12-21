#pragma once
#ifdef __ANDROID__
#include <cstdint>
#include <atomic>
namespace dds {
inline thread_local unsigned layout=0;
enum { Inventory=1, File=2, Title=4, Pending=8, Map=16, Pause=32, TvMenu=64, Request=128 };
inline std::atomic<bool> blocked{false};
// A missing stage is not evidence of the title screen. The game clears
// its stage name during area changes, and the two scans can straddle it.
// The live-scene painter can reset the fader color to opaque after it
// draws. Its progress counter remains valid across the framebuffer handoff.
constexpr unsigned darkness(unsigned phase,unsigned count,unsigned duration,unsigned color) {
    if(phase!=3 && phase!=2) return phase==0?255u:0u;
    if(!duration) return color;
    unsigned t=count>=duration?255u:count*255u/duration;
    return phase==3?t:255u-t;
}
struct StageDisplay {
    bool title=true;
    unsigned resolve(bool named,bool isTitle,unsigned phase,unsigned alpha) {
        if(named) title=isTitle;
        if(title) return Title;
        unsigned dark=phase==0?255u:(phase==2 || phase==3)?alpha:0u;
        return dark<<8;
    }
};
constexpr unsigned fade(unsigned flags) { return (flags>>8)&255u; }
constexpr unsigned Records=1u<<28;
constexpr unsigned FileTV=1u<<29, FilePad=1u<<30;
constexpr unsigned Black=1u<<16;
constexpr unsigned Retained=1u<<17;
// GamePad disappears before the live camera stops. Keep its page while
// letting TV scans through until the game switches to its enlarged copy.
constexpr unsigned RetainedTV=1u<<18;
constexpr unsigned tvBase(unsigned flags) { return (flags>>20)&255u; }
// On the 103-step field exit the last live scan precedes the camera
// and paint flags by one logic step. Leave one more step for interpolation.
constexpr bool liveScan(unsigned duration,unsigned count,unsigned paint) {
    if(duration==103 && count>=25) return false;
    return paint==255;
}
struct FadeOut {
    unsigned page=0,base=0;
    bool active=false,camera=false,tvFrozen=false;
    bool retain(unsigned phase,bool pad,bool livePaint) {
        if(phase!=3 || !page) return false;
        active=true;
        if(pad) return true;
        // On the handoff step the camera still runs, but the live painter
        // no longer restores opaque color after drawing its fade.
        if(!camera || !livePaint) tvFrozen=true;
        return tvFrozen;
    }
    unsigned frame(unsigned flags,unsigned phase) {
        camera=false;
        if(phase!=3 || (flags&(Title|File|Pause|TvMenu))) {
            active=tvFrozen=false;
            base=0;
        }
        if(active) {
            if(tvFrozen) flags|=RetainedTV|(base<<20);
            else base=fade(flags);
            return (flags&~(Map|Inventory))|page|Retained;
        }
        if(!(flags&Pending)) {
            unsigned next=flags&(Inventory|Map);
            page=(!(flags&(Title|File|Pause|TvMenu)) && (next==Inventory || next==Map))?next:0;
        }
        return flags;
    }
};
inline thread_local FadeOut outgoing;

// While an area is loading, never expose the uncomposed 16:9 scan.
// Allow a short settling interval for the new inventory/map to appear.
struct SceneCover {
    unsigned settle=0;
    unsigned resolve(unsigned flags) {
        if(flags&(Title|File|TvMenu|Pause)) { settle=0; return flags; }
        const auto page=flags&(Map|Inventory);
        if(fade(flags)) settle=12;
        else if(settle) --settle;
        if(fade(flags)==255 || (settle && (page==0 || page==(Map|Inventory))))
            return flags|Black;
        if(page && !fade(flags)) settle=0;
        return flags;
    }
};
// Some GamePad swaps between tabs draw only the common header. Keep the
// last complete frame and its hit layout until one page owns two swaps.
struct PageSwitch {
    unsigned candidate=0, gaps=0;
    bool hold(unsigned previous,unsigned flags) {
        constexpr unsigned pages=Inventory|Map;
        unsigned from=previous&pages,to=flags&pages;
        if(!from || (flags&(Black|File|Title|TvMenu)) || (previous&Black) || from==to) {
            gaps=candidate=0;
            return false;
        }
        if(!to || to==pages) {
            candidate=0;
            return ++gaps<=10;
        }
        gaps=0;
        if(candidate==to) { candidate=0; return false; }
        candidate=to;
        return true;
    }
};
// Each widget is cropped in original 960x540 units and placed on the
// 960x720 canvas with ONE scale. Hit testing uses the same rectangles.
struct Widget { float x,y,w,h,left,top,scale; int style=2; };
template<class Draw> void compose(unsigned flags,Draw draw){
    if(flags & Black) return;
    if(flags & (Inventory|Map)){
        draw(Widget{0,0,525,75,12,6,1.18f});
        if(flags & Inventory){
            draw(Widget{0,77,960,103,0,111,1});
            for(int r=0;r<3;r++)for(int c=0;c<7;c++){
                const float center=88+132*c;
                draw(Widget{center-58,190.f+93*r,116,92,center-68,239.f+134*r,1.17f,(r==2&&c==6)?4:3});
            }
            // Reserve a separate hit region below the last row for the info button.
            draw(Widget{0,481,740,59,0,661,.90f,5});
            draw(Widget{740,481,180,36,672,661,1.6f,5});
        }else{
            draw(Widget{0,78,225,83,667,4,1.08f});
            draw(Widget{223,84,522,438,123,103,1.37f});
            draw(Widget{843,108,117,202,841,302,1});
            draw(Widget{843,312,117,202,2,302,1});
        }
    }else if(flags & File){
        // Keep the legend and the keyboard in disjoint hit regions.
        const bool list=flags & Records;
        const float x=list?140:70, width=960-2*x;
        const float k=list?1.424f:960.f/820.f, left=list?-4:0, top=list?0:64;
        // Preserve the full ornamental ends of both buttons. Keep the
        // horizontal rule continuous above and below the legend.
        draw(Widget{x,17,width,29,left,top,k,6});
        draw(Widget{x,46,width-145,56,left,top+29*k,k,list?7:8});
        draw(Widget{808,46,145,56,left+(width-145)*k,top+29*k,k,6});
        draw(Widget{x,102,width,421,left,top+85*k,k,6});
    }else if(flags & Title){
        draw(Widget{0,17,960,506,-203,0,1.424f});
    }else{
        draw(Widget{0,0,960,540,0,90,1});
    }
}
inline bool hit(unsigned flags,float& x,float& y){
    float px=x*960,py=y*720;
    bool found=false;
    compose(flags,[&](Widget w){
        float dx=(px-w.left)/w.scale,dy=(py-w.top)/w.scale;
        if(dx>=0 && dy>=0 && dx<w.w && dy<w.h){
            x=(w.x+dx)/960; y=(w.y+dy)/540; found=true;
        }
    });
    return found;
}
}
#endif
