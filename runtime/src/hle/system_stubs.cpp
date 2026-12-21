// Libraries the game uses for system integration and online features.
// Online services (Miiverse, SpotPass, accounts) report "unavailable".
#include "../crashrec.h"
#include "../dds_layout.h"
#include "../dds_front.h"
#include "../runtime.h"
#include "../input.h"
#include "../rumble.h"
#include "../motion/motion.h"

namespace interp { uint64_t logic_steps(); }

// nn::Result: bit 31 set = failure
static constexpr uint32_t kResultOk = 0;
static constexpr uint32_t kResultFail = 0xA0000000;

// ---- nn_act (accounts)
HLE(nn_act, Initialize__Q2_2nn3actFv) { ret(c, kResultOk); }
HLE(nn_act, Finalize__Q2_2nn3actFv) { ret(c, kResultOk); }
HLE(nn_act, GetSlotNo__Q2_2nn3actFv) { ret(c, 1); }
HLE(nn_act, GetPrincipalId__Q2_2nn3actFv) { ret(c, 0); }
HLE(nn_act, GetParentalControlSlotNoEx__Q2_2nn3actFPUcUc) { st8(arg(c, 0), 1); ret(c, kResultOk); }
HLE(nn_act, GetUuid__Q2_2nn3actFP7ACTUuid) { memset(mem::ptr(arg(c, 0)), 0, 16); ret(c, kResultOk); }

// ---- nn_ac (network connection)
HLE(nn_ac, Initialize__Q2_2nn2acFv) { ret(c, kResultOk); }
HLE(nn_ac, Finalize__Q2_2nn2acFv) { ret(c, kResultOk); }
HLE(nn_ac, Connect__Q2_2nn2acFv) { ret(c, kResultFail); }
HLE(nn_ac, Close__Q2_2nn2acFv) { ret(c, kResultOk); }
HLE(nn_ac, GetLastErrorCode__Q2_2nn2acFPUi) { st32(arg(c, 0), 1100); ret(c, kResultOk); }

// ---- nn_boss (SpotPass)
HLE(nn_boss, Initialize__Q2_2nn4bossFv) { ret(c, kResultFail); }
HLE(nn_boss, IsInitialized__Q2_2nn4bossFv) { ret(c, 0); }
HLE(nn_boss, Finalize__Q2_2nn4bossFv) {}
// play report (usage statistics upload): accepted and dropped
HLE(nn_boss, __ct__Q3_2nn4boss17PlayReportSettingFv) { ret(c, arg(c, 0)); }
HLE(nn_boss, __dt__Q3_2nn4boss17PlayReportSettingFv) {}
HLE(nn_boss, Initialize__Q3_2nn4boss17PlayReportSettingFPvUi) {}
HLE(nn_boss, Set__Q3_2nn4boss17PlayReportSettingFUiT1) { ret(c, 1); }
HLE(nn_boss, __ct__Q3_2nn4boss4TaskFv) { ret(c, arg(c, 0)); }
HLE(nn_boss, __dt__Q3_2nn4boss4TaskFv) {}
HLE(nn_boss, Initialize__Q3_2nn4boss4TaskFPCcUi) { ret(c, kResultFail); }
HLE(nn_boss, IsRegistered__Q3_2nn4boss4TaskCFv) { ret(c, 0); }
HLE(nn_boss, Register__Q3_2nn4boss4TaskFRQ3_2nn4boss11TaskSetting) { ret(c, kResultFail); }
HLE(nn_boss, StartScheduling__Q3_2nn4boss4TaskFb) { ret(c, kResultFail); }

// ---- nn_olv (Miiverse)
HLE(nn_olv, Initialize__Q2_2nn3olvFPCQ3_2nn3olv15InitializeParam) { ret(c, kResultFail); }
HLE(nn_olv, IsInitialized__Q2_2nn3olvFv) { ret(c, 0); }
HLE(nn_olv, Finalize__Q2_2nn3olvFv) { ret(c, kResultOk); }
HLE(nn_olv, GetErrorCode__Q2_2nn3olvFRCQ2_2nn6Result) { ret(c, 0); }
// posting parameters are built and accepted; the post itself fails
HLE(nn_olv, __ct__Q3_2nn3olv15InitializeParamFv) { ret(c, arg(c, 0)); }
HLE(nn_olv, SetWork__Q3_2nn3olv15InitializeParamFPUcUi) { ret(c, kResultOk); }
HLE(nn_olv, __ct__Q3_2nn3olv28UploadPostDataByPostAppParamFv) { ret(c, arg(c, 0)); }
HLE(nn_olv, __dt__Q3_2nn3olv28UploadPostDataByPostAppParamFv) {}
HLE(nn_olv, SetWork__Q3_2nn3olv28UploadPostDataByPostAppParamFPUcUi) { ret(c, kResultOk); }
HLE(nn_olv, SetFlags__Q3_2nn3olv28UploadPostDataByPostAppParamFUi) { ret(c, kResultOk); }
HLE(nn_olv, SetBodyTextMaxLength__Q3_2nn3olv28UploadPostDataByPostAppParamFUi) { ret(c, kResultOk); }
HLE(nn_olv, SetExternalImageData__Q3_2nn3olv15UploadParamBaseFPCUcUi) { ret(c, kResultOk); }
HLE(nn_olv, AddCommonData__Q3_2nn3olv15UploadParamBaseFUiPCUcT1) { ret(c, kResultOk); }
HLE(nn_olv, GetDataTypeNum__Q3_2nn3olv15UploadParamBaseCFUi) { ret(c, 0); }
HLE(nn_olv, UploadPostDataByPostApp__Q2_2nn3olvFPCQ3_2nn3olv28UploadPostDataByPostAppParam) { ret(c, kResultFail); }

// ---- nn_nfp (amiibo): see nfp.cpp

// ---- sockets / curl
HLE(nsysnet, socket_lib_init) { ret(c, 0); }
HLE(nsysnet, socket_lib_finish) { ret(c, 0); }
HLE(nsysnet, NSSLInit) { ret(c, 0); }
HLE(nsysnet, NSSLFinish) { ret(c, 0); }
HLE(nlibcurl, curl_global_init) { ret(c, 0); }  // CURLE_OK (the network itself is unavailable: nn_ac)
HLE(nlibcurl, curl_global_init_mem) { ret(c, 0); }
HLE(nlibcurl, curl_global_cleanup) {}

// ---- proc_ui (foreground/background lifecycle)
HLE(proc_ui, ProcUIInit) {}
HLE(proc_ui, ProcUIInitEx) {}
HLE(proc_ui, ProcUIShutdown) {}
HLE(proc_ui, ProcUIRegisterCallback) {}
HLE(proc_ui, ProcUIDrawDoneRelease) {}
HLE(proc_ui, ProcUIProcessMessages) { ret(c, 0); }  // PROCUI_STATUS_IN_FOREGROUND

// ---- vpad (GamePad): keyboard / host controllers
namespace padscore { void count_vpad_read(); }  // hle/padscore.cpp
HLE(vpad, VPADSetButtonProcMode) {}
HLE(vpad, VPADEnableGyroZeroPlay) {}
HLE(vpad, VPADSetGyroZeroPlayParam) {}
#ifdef __ANDROID__
#include "../overlay/overlay.h"
#include <jni.h>
#include <atomic>
// Low bits hold current DDS keys, high bits latch rising edges until VPADRead.
// Consume both in one transaction so a racing release cannot erase a short tap.
// SDL gamepad sensors don't include the Android device's own IMU.
static constexpr uint64_t ddsImu=0x4444530000000001ULL;
extern "C" JNIEXPORT void JNICALL Java_org_girdenia_twilight_DdsMotion_active(JNIEnv*,jclass,jboolean enabled){
    if(!enabled){motion::controller_gone(ddsImu);return;}
    auto settings=motion::settings();
    settings.source=motion::kController;
    motion::set_settings(settings);
    const auto applied=motion::settings().tuning;
    LOG("[gyro] DDS sensitivity x=%.2f y=%.2f",applied.sensitivity_x,applied.sensitivity_y);
}
extern "C" JNIEXPORT void JNICALL Java_org_girdenia_twilight_DdsMotion_sample(
    JNIEnv*,jclass,jlong time,jfloat x,jfloat y,jfloat z,jfloat ax,jfloat ay,jfloat az){
    const float g[]={x,y,z},a[]={ax,ay,az};
    motion::controller_sample(ddsImu,uint64_t(time),g,a);
}
static std::atomic<uint32_t> ddsButtons{};
extern "C" JNIEXPORT jint JNICALL Java_org_girdenia_twilight_Front_status(JNIEnv*,jclass,jboolean active){
    dds::dual.store(active);
    return dds::front.load();
}
extern "C" JNIEXPORT void JNICALL Java_org_girdenia_twilight_Front_start(JNIEnv*,jclass){
    auto mode=dds::front.load()&15;
    if(mode==1 || mode==2 || mode==4) ddsButtons.fetch_or(0x80000000u);
}
extern "C" JNIEXPORT void JNICALL Java_org_girdenia_twilight_DdsInput_publish(
        JNIEnv*,jclass,jint keys,jboolean reset) {
    if (reset) { ddsButtons.store(0); return; }
    uint32_t held = unsigned(keys) & 0xffff;
    auto old = ddsButtons.load();
    while (!ddsButtons.compare_exchange_weak(old, (old&0xffff0000u) | held | ((held&~old)<<16))) {}
}
#endif
HLE(vpad, VPADRead) {
    // (chan, VPADStatus* buf, count, int32* error) -> samples written
    uint32_t chan = arg(c, 0), st = arg(c, 1), count = arg(c, 2), err = arg(c, 3);
    // debug: TPHD_TRACE_VPAD=n logs the guest call chain of the first n reads
    static int trace = getenv("TPHD_TRACE_VPAD") ? atoi(getenv("TPHD_TRACE_VPAD")) : 0;
    if (trace > 0) {
        trace--;
        char buf[256];
        int n = snprintf(buf, sizeof buf, "[vpad] read from lr=%08X", c->lr);
        for (uint32_t sp = c->r[1], i = 0; i < 8 && sp; i++) {
            uint32_t prev = ld32(sp);
            if (!prev || prev <= sp) break;
            n += snprintf(buf + n, sizeof buf - n, " <- %08X", ld32(prev + 4));
            sp = prev;
        }
        LOG("%s", buf);
    }
    if (chan != 0 || !st || (int32_t)count <= 0) {
        if (err) st32(err, (uint32_t)-2);  // VPAD_READ_INVALID_CONTROLLER
        ret(c, 0);
        return;
    }
    static uint32_t last_hold = 0;
    const bool repeat = false;  // (frame interpolation repeated samples; TP HD runs at 30 fps)
    input::PadState p = crashrec::read(0);  // live input, recorded/replayed by crash recovery
#ifdef __ANDROID__
    // Story save has no native touch manager. Move its own focus and only
    // confirm the already selected item on a fresh tap. Never queue A.
    static bool touched=false;
    static int destination=-1;
    static unsigned previous=0;
    const unsigned dialog=dds::front.load();
    const bool story=dds::storySave && (dialog&15)==7;
    if(!story || p.buttons || overlay::blocks_input())destination=-1;
    else {
        const unsigned state=dialog>>20, cursor=(dialog>>12)&255;
        const float x=p.tx*960, y=p.ty*540;
        const bool tap=p.touch && !touched;
        if(state!=49 && state!=50)destination=-1;
        if(tap && state==49){
            int row=-1;
            if(x>205 && x<755)for(int i=0;i<3;++i)
                if(std::abs(y-(165+105*i))<40)row=i;
            if(x>510 && x<690 && y>437 && y<472)row=4;
            if(row>=0 && unsigned(row)==cursor)p.buttons|=input::kA;
            else destination=row;
        }
        if(state==49 && destination>=0 && cursor<=4){
            if(cursor==unsigned(destination))destination=-1;
            else if(previous!=dialog)p.buttons|=cursor<unsigned(destination)?input::kDown:input::kUp;
        }
        if(tap && (state==1 || state==52) && y>432 && y<480){
            int choice=(x>262 && x<465)?0:(x>494 && x<696)?1:-1;
            if(choice>=0){
                // The guest stores the answer as a boolean (left=yes).
                if(dds::choice.load()==unsigned(1-choice))p.buttons|=input::kA;
                else p.buttons|=choice?input::kRight:input::kLeft;
            }
        }
        if(tap && state==8 && ((x>205 && x<755 && y>145 && y<373) ||
                                     (x>690 && x<807 && y>42 && y<92)))p.buttons|=input::kA;
        if(tap && y>43 && y<95 && x>735 && x<801 && (state==49 || state==52))p.buttons|=input::kB;
    }
    previous=destination<0?0:dialog;
    touched=p.touch;
    if(story)p.touch=false;
    const auto fresh = ddsButtons.fetch_and(0xffffu);
    if (!input::pro_controller() && !overlay::blocks_input())
        p.buttons |= (fresh | (fresh>>16)) & 0xffff;
#endif
    padscore::count_vpad_read();  // which controller the game plays with (hle/pad_choice.h)
    if (input::pro_controller()) {  // GamePad on the table: screen and touch only
        p.buttons = 0;
        p.lx = p.ly = p.rx = p.ry = 0;
    } else if (!repeat) {
        motion::right_stick(p.rx, p.ry);  // for the gyro log
    }
    uint32_t hold = p.buttons;
    auto stick_dirs = [&](float x, float y, uint32_t up, uint32_t down, uint32_t left, uint32_t right) {
        // stick-as-button bits with hysteresis, like the real VPAD library
        auto dir = [&](float v, bool held, uint32_t bit) { if (v >= 0.5f || (held && v >= 0.1f)) hold |= bit; };
        dir(-x, last_hold & left, left); if (!(hold & left)) dir(x, last_hold & right, right);
        dir(-y, last_hold & down, down); if (!(hold & down)) dir(y, last_hold & up, up);
    };
    stick_dirs(p.lx, p.ly, 0x10000000, 0x08000000, 0x40000000, 0x20000000);
    stick_dirs(p.rx, p.ry, 0x01000000, 0x00800000, 0x04000000, 0x02000000);
    if (repeat) hold = last_hold;  // buttons (and the stick-as-button bits) change on full passes only

    memset(mem::ptr(st), 0, 0xAC);
    st32(st + 0x00, hold);
    st32(st + 0x04, hold & ~last_hold);   // trig
    st32(st + 0x08, last_hold & ~hold);   // release
#ifdef __ANDROID__
    if ((hold & ~last_hold) & (input::kUp | input::kDown)) dds::layout|=dds::Request;
    if (dds::blocked.load()) p.touch=false;
#endif
    last_hold = hold;
    {  // debug: TPHD_PAD_TRACE=path logs each read: logic step, repeated, buttons, trigger
        static FILE* pt = getenv("TPHD_PAD_TRACE") ? fopen(getenv("TPHD_PAD_TRACE"), "w") : nullptr;
        if (pt) { fprintf(pt, "%llu %d %08X %08X\n", (unsigned long long)interp::logic_steps(), (int)repeat, hold, ld32(st + 4)); fflush(pt); }
    }
    stf32(st + 0x0C, p.lx); stf32(st + 0x10, p.ly);
    stf32(st + 0x14, p.rx); stf32(st + 0x18, p.ry);
    {  // motion sensors (motion/motion.h). TPHD reads only the direction matrix (0x6C..0x8F): its
       // first-person camera turns by the change from one frame to the next (dCamera_c::CalcSubjectAngle)
        const motion::VpadMotion m = motion::vpad(repeat);
        auto vec = [&](uint32_t at, const motion::Vec3& v) { stf32(at, v.x); stf32(at + 4, v.y); stf32(at + 8, v.z); };
        vec(st + 0x1C, m.acc);
        stf32(st + 0x28, m.acc_magnitude);
        stf32(st + 0x2C, m.acc_variation);
        stf32(st + 0x30, m.acc_xy[0]); stf32(st + 0x34, m.acc_xy[1]);
        vec(st + 0x38, m.gyro);
        vec(st + 0x44, m.angle);
        for (int i = 0; i < 3; i++) vec(st + 0x6C + i * 0xC, m.dir[i]);
    }
    // touch panel, raw coordinates as the hardware reports them (mapping from Cemu)
    static uint16_t last_tx = 0, last_ty = 0;
    if (p.touch) {
        last_tx = (uint16_t)(p.tx * 3883.0f + 92.0f);
        last_ty = (uint16_t)(4095.0f - p.ty * 3694.0f - 254.0f);
    }
    for (uint32_t tp = 0x52; tp <= 0x62; tp += 8) {
        st16(st + tp + 0, last_tx);
        st16(st + tp + 2, last_ty);
        st16(st + tp + 4, p.touch ? 1 : 0);
        st16(st + tp + 6, p.touch ? 0 : 3);  // validity: 0 = valid, 3 = invalid XY
    }
    st8(st + 0xA0, 0xFF); st8(st + 0xA3, 0xFF);                // slide volume
    st8(st + 0xA1, 0xC0);                                      // battery full
    if (err) st32(err, 0);
    ret(c, 1);
}
// raw touch coordinates -> 1280x720 screen space
static void tp_to_screen(uint32_t out, uint32_t raw, int w, int h) {
    int x = std::max<int>(ld16(raw) - 92, 0), y = std::max<int>(4095 - (int)ld16(raw + 2) - 254, 0);
    st16(out, (uint16_t)(x / 3883.0 * w));
    st16(out + 2, (uint16_t)(y / 3694.0 * h));
    st16(out + 4, ld16(raw + 4));
    st16(out + 6, ld16(raw + 6));
}
HLE(vpad, VPADGetTPCalibratedPoint) { tp_to_screen(arg(c, 1), arg(c, 2), 1280, 720); }
HLE(vpad, VPADGetTPCalibratedPointEx) {
    int res = (int)arg(c, 1);  // 0 = 1920x1080, 1 = 1280x720, 2 = 854x480
    tp_to_screen(arg(c, 2), arg(c, 3), res == 0 ? 1920 : res == 2 ? 854 : 1280, res == 0 ? 1080 : res == 2 ? 480 : 720);
}
// The GamePad motor: the game sends a pattern of up to 120 bits (not bytes), played at 120 bits a
// second; it stops by itself at the end, and an empty pattern or VPADStopMotor stops it at once.
// rumble.h turns that into what the host controllers' motors do.
HLE(vpad, VPADControlMotor) {
    // (chan, uint8* pattern, uint8 length in bits) -> int32 error
    uint32_t chan = arg(c, 0), pattern = arg(c, 1), nbits = std::min<uint32_t>(arg(c, 2) & 0xFF, rumble::Motor::kMaxBits);
    uint8_t bits[rumble::Motor::kMaxBits / 8] = {};
    for (uint32_t i = 0; pattern && i < (nbits + 7) / 8; i++) bits[i] = ld8(pattern + i);
    TRACE("[pad] VPADControlMotor(%u, %u bits)", chan, nbits);
    rumble::gamepad_pattern(chan, pattern ? bits : nullptr, nbits);
    ret(c, 0);
}
HLE(vpad, VPADStopMotor) { rumble::gamepad_stop(arg(c, 0)); }
HLE(vpadbase, VPADBASEGetHeadphoneStatus) { ret(c, 0); }

// ---- padscore (Wii Remote / Pro Controller): see padscore.cpp

// ---- sysapp
HLE(sysapp, SYSLaunchSettings) { ret(c, 0); }
// launched directly, with no arguments: the caller's request slots keep their null data
HLE(sysapp, SYSGetArguments) { ret(c, 0); }
HLE(sysapp, SYSSwitchToEManual) {}  // there is no electronic manual to open

// ---- erreula (looked up through OSDynLoad): the error viewer is never shown
HLE(erreula, ErrEulaSetVersion__3RplFi) {}
HLE(erreula, ErrEulaPlayAppearSE__3RplFb) {}
HLE(erreula, ErrEulaJump__3RplFPCcUi) {}
HLE(sysapp, SYSLaunchAccount) { ret(c, 0); }
