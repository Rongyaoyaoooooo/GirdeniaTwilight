// Standalone Android NDK test for the dual-screen composition and its inverse.
#include "../runtime/src/dds_layout.h"
#include <cassert>
#include <cmath>
#include <initializer_list>

int main() {
    for(int i=0;i<3;++i){
        float x=.5f,y=(148.f+105*i)*1.424f/720;
        assert(dds::hit(dds::File|dds::Records,x,y));
        assert(std::abs(y-(165.f+105*i)/540)<.001);
    }
    for(unsigned source : {dds::FileTV,dds::FilePad}){
        unsigned f=dds::File|dds::Records|source;
        dds::SceneCover saveCover;
        assert(saveCover.resolve(f)==f);
        float x=316.f/960,y=620.f/720;
        assert(dds::hit(f,x,y));
        assert(x*960>262 && x*960<465 && y*540>432 && y*540<480);
    }
    // The RG DDS area transition keeps reporting opaque paint for the
    // first 27 steps, then switches to the actual fade alpha.
    for(unsigned i=0;i<=100;++i) {
        unsigned value=i*255/100;
        assert(dds::darkness(3,i,100,i<27?255:value)==value);
        assert(dds::darkness(2,i,100,0)==255-value);
    }
    assert(dds::darkness(3,0,0,11)==11);
    assert(dds::liveScan(103,24,255));
    assert(!dds::liveScan(103,25,255));
    assert(dds::liveScan(60,25,255));
    assert(!dds::liveScan(60,25,110));
    dds::StageDisplay stage;
    dds::SceneCover cover;
    assert(stage.resolve(false,false,1,0)==dds::Title);
    assert(stage.resolve(true,true,1,0)==dds::Title);
    assert(stage.resolve(true,false,1,255)==0);
    for(unsigned page : {unsigned(dds::Map),unsigned(dds::Inventory)}) {
        for(unsigned a=0;a<255;++a) {
            unsigned layout=cover.resolve(page|stage.resolve(false,false,3,a));
            assert(!(layout&(dds::Title|dds::Black)) && dds::fade(layout)==a);
        }
        for(int i=0;i<60;++i) {
            unsigned layout=cover.resolve(stage.resolve(false,false,0,0));
            assert((layout&dds::Black) && !(layout&dds::Title));
            float x=.5f,y=.5f;
            assert(!dds::hit(layout,x,y));
        }
        for(int a=255;a>=0;--a) {
            unsigned layout=cover.resolve(page|stage.resolve(true,false,2,a));
            assert(!(layout&dds::Title) && dds::fade(layout)==unsigned(a));
        }
        assert(cover.resolve(page)==page);
    }
    assert(stage.resolve(true,true,1,0)==dds::Title);
    for(unsigned page : {unsigned(dds::Inventory),unsigned(dds::Map)}) {
        dds::FadeOut out;
        assert(!out.retain(1,true,true));
        assert(out.frame(page,1)==page);
        for(unsigned alpha=1;alpha<255;++alpha) {
            assert(out.retain(3,true,true));
            // The live window is camera-driven, not a fixed number of frames.
            unsigned handoff=page==dds::Map?69:18;
            out.camera=alpha<=handoff;
            assert(out.retain(3,false,alpha<handoff)==(alpha>=handoff));
            unsigned flags=out.frame(alpha<<8,3);
            assert(bool(flags&dds::RetainedTV)==(alpha>=handoff));
            assert(dds::tvBase(flags)==(alpha>=handoff?handoff-1:0));
            assert((flags&dds::Retained) && (flags&page));
            assert(dds::fade(flags)==alpha);
            assert(!(cover.resolve(flags)&dds::Black));
        }
        assert(!out.retain(0,false,true));
        assert(cover.resolve(out.frame(255<<8,0))&dds::Black);
        assert(!out.retain(2,false,true));
        assert(out.frame(page,2)==page);
        out.frame(dds::Title,1);
        assert(!out.retain(3,true,true));
    }
    dds::PageSwitch tabs;
    for(unsigned page : {unsigned(dds::Inventory),unsigned(dds::Map)}) {
        unsigned other = (dds::Inventory|dds::Map)^page;
        assert(!tabs.hold(page,page));
        assert(tabs.hold(page,0));
        assert(tabs.hold(page,page|other));
        assert(tabs.hold(page,other));
        assert(!tabs.hold(page,other));
        assert(!tabs.hold(page,dds::Title));
        for(int i=0;i<10;++i) assert(tabs.hold(page,0));
        assert(!tabs.hold(page,0));
    }
    for (unsigned flags : {0u, 1u, 2u, 2u|dds::Records, 4u, 16u, 33u, 48u}) {
        unsigned count=0;
        float slotsBottom=0;
        dds::compose(flags,[&](dds::Widget w){
            assert(w.scale>0 && w.x>=0 && w.y>=0 && w.x+w.w<=960 && w.y+w.h<=540);
            if((flags&dds::Map) && w.y==78) {
                assert(w.left>632 && w.top+w.h*w.scale<99 && w.left+w.w*w.scale<=960);
            }
            if(flags&dds::Inventory){
                if(w.style==3 || w.style==4) slotsBottom=std::fmax(slotsBottom,w.top+w.h*w.scale);
                if(w.style==5){
                    assert(w.top>slotsBottom && w.top+w.h*w.scale<=720);
                    assert(w.left>=0 && w.left+w.w*w.scale<=960);
                    if(w.x==740) assert(w.scale>=1.5f);
                }
            }
            for(float u : {.1f,.5f,.9f}) for(float v : {.1f,.5f,.9f}){
                float x=(w.left+w.w*w.scale*u)/960;
                float y=(w.top+w.h*w.scale*v)/720;
                if(x<0 || x>=1 || y<0 || y>=1)continue;
                assert(dds::hit(flags,x,y));
                assert(std::abs(x*960-w.x-w.w*u)<.002f);
                assert(std::abs(y*540-w.y-w.h*v)<.002f);
            }
            ++count;
        });
        assert(count==((flags&dds::Inventory)?25u:(flags&dds::Map)?5u:(flags&dds::File)?4u:1u));
    }
}
