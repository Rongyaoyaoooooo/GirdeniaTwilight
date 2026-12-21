// CoreAudio output (default output AudioUnit) pulling from a single-producer ring buffer.
// TPHD_AUDIO_DUMP=file.wav additionally records everything pushed by the game.
// TPHD_NO_AUDIO=1 skips opening the device (the mix still runs and can be dumped).
#include "audio_out.h"
#ifdef __ANDROID__
#include <aaudio/AAudio.h>
#include <algorithm>
#include <thread>
#include <chrono>
#endif

#if defined(__APPLE__) && !defined(TPHD_SDL_HOST)
#include <AudioToolbox/AudioToolbox.h>
#else
#include <SDL3/SDL.h>
#endif

#include <atomic>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <mutex>
#include <vector>

#include "runtime.h"

namespace audio {
namespace {

constexpr int kCapacity = 1 << 15;  // frames (~680 ms)
#ifdef __ANDROID__
constexpr int kTarget = kRate * 18 / 1000;
#else
constexpr int kTarget = kRate * 40 / 1000;
#endif

int16_t g_ring[kCapacity * 2];
std::atomic<uint32_t> g_read{0}, g_write{0};
std::atomic<bool> g_started{false};
std::atomic<bool> g_flush{false};  // consumer skips everything queued
#if defined(__APPLE__) && !defined(TPHD_SDL_HOST)
AudioComponentInstance g_unit = nullptr;
#else
#ifndef __ANDROID__
SDL_AudioStream* g_unit = nullptr;
#endif
#endif

std::atomic<uint64_t> g_underrun{0}, g_dropped{0};

FILE* g_dump = nullptr;
uint32_t g_dump_frames = 0;

void write_wav_header() {
    uint32_t data = g_dump_frames * 4;
    uint8_t h[44];
    auto u32 = [&](int o, uint32_t v) { memcpy(h + o, &v, 4); };
    auto u16 = [&](int o, uint16_t v) { memcpy(h + o, &v, 2); };
    memcpy(h, "RIFF", 4);
    u32(4, 36 + data);
    memcpy(h + 8, "WAVEfmt ", 8);
    u32(16, 16);
    u16(20, 1);
    u16(22, 2);
    u32(24, kRate);
    u32(28, kRate * 4);
    u16(32, 4);
    u16(34, 16);
    memcpy(h + 36, "data", 4);
    u32(40, data);
    long pos = ftell(g_dump);
    fseek(g_dump, 0, SEEK_SET);
    fwrite(h, 1, 44, g_dump);
    fseek(g_dump, pos, SEEK_SET);
    fflush(g_dump);
}

void pull(int16_t* out,uint32_t frames) {
    uint32_t r = g_read.load(std::memory_order_relaxed), w = g_write.load(std::memory_order_acquire);
    if (g_flush.exchange(false)) r = w;
#ifdef __ANDROID__
    // Only the consumer may advance the read pointer. Discard stale sound
    // after a route change or suspended output, never during normal pacing.
    const auto goal=uint32_t(target_frames());
    if(w-r>std::max<uint32_t>(kRate*56/1000,frames+goal+576)){
        g_dropped+=w-r-frames-goal;
        r=w-frames-goal;
    }
#endif
    uint32_t avail = w - r, n = std::min<uint32_t>(avail, frames);
    for (uint32_t i = 0; i < n; i++) {
        uint32_t idx = (r + i) & (kCapacity - 1);
        out[i * 2] = g_ring[idx * 2];
        out[i * 2 + 1] = g_ring[idx * 2 + 1];
    }
    if (n < frames) {  // underrun: silence
        memset(out + n * 2, 0, (frames - n) * 4);
        g_underrun += frames - n;
    }
    g_read.store(r + n, std::memory_order_release);
}
#if defined(__APPLE__) && !defined(TPHD_SDL_HOST)
OSStatus render(void*,AudioUnitRenderActionFlags*,const AudioTimeStamp*,UInt32,UInt32 frames,AudioBufferList* io) {
    pull((int16_t*)io->mBuffers[0].mData,frames);return noErr;
}
#else
void SDLCALL render(void*,SDL_AudioStream* stream,int additional,int) {
    // SDL requests input bytes in our configured S16/stereo format. Keep the callback bounded.
    int16_t samples[1024*2];
    while(additional>0) { uint32_t frames=std::min(additional/4,1024);if(!frames)break;
      pull(samples,frames);if(!SDL_PutAudioStreamData(stream,samples,(int)frames*4))break;additional-=(int)frames*4;
    }
}
#endif

#ifdef __ANDROID__
// AX is the sole producer. Let AAudio pull directly from its ring instead
// of adding SDL's triple buffer, particularly on large A2DP bursts.
static std::atomic<bool> ready{}, foreground{true};
static std::atomic<unsigned> routeVersion{};
static std::atomic<int> target{kTarget};
static float volume=1.f;
static aaudio_data_callback_result_t output(AAudioStream*,void*,void* data,int32_t n) {
    auto out=static_cast<int16_t*>(data);
    if(!foreground.load())memset(out,0,n*4);
    else {
        pull(out,n);
        if(volume!=1.f)for(int i=0;i<n*2;i++)out[i]=int16_t(out[i]*volume);
    }
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}
static void disconnected(AAudioStream*,void*,aaudio_result_t){
    ++routeVersion;
    routeVersion.notify_one();
}
static bool SDLCALL lifecycle(void*,SDL_Event* e) {
    if(e->type==SDL_EVENT_WILL_ENTER_BACKGROUND || e->type==SDL_EVENT_DID_ENTER_FOREGROUND){
        foreground=e->type==SDL_EVENT_DID_ENTER_FOREGROUND;
        ++routeVersion;
        routeVersion.notify_one();
    }
    return true;
}
// Open, close and reconnect on a single owner thread. None of those
// operations may block the audio callback, the AX thread or Android UI.
static void routeWorker(){
    AAudioStream* stream=nullptr;
    for(;;){
        unsigned v=routeVersion.load();
        ready=false;
        if(stream){
            AAudioStream_requestStop(stream);
            AAudioStream_close(stream);
            stream=nullptr;
        }
        g_flush=true;
        if(!foreground.load()){routeVersion.wait(v);continue;}
        AAudioStreamBuilder* b=nullptr;
        auto r=AAudio_createStreamBuilder(&b);
        if(r==AAUDIO_OK){
            AAudioStreamBuilder_setUsage(b,AAUDIO_USAGE_GAME);
            AAudioStreamBuilder_setContentType(b,AAUDIO_CONTENT_TYPE_MUSIC);
            AAudioStreamBuilder_setSampleRate(b,kRate);
            AAudioStreamBuilder_setChannelCount(b,2);
            AAudioStreamBuilder_setFormat(b,AAUDIO_FORMAT_PCM_I16);
            AAudioStreamBuilder_setPerformanceMode(b,AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
            AAudioStreamBuilder_setSharingMode(b,AAUDIO_SHARING_MODE_SHARED);
            AAudioStreamBuilder_setDataCallback(b,output,nullptr);
            AAudioStreamBuilder_setErrorCallback(b,disconnected,nullptr);
            r=AAudioStreamBuilder_openStream(b,&stream);
            AAudioStreamBuilder_delete(b);
        }
        if(r==AAUDIO_OK){
            const int burst=AAudioStream_getFramesPerBurst(stream);
            const int size=std::max(480,burst>=768?burst+512:burst*2);
            int actual=AAudioStream_setBufferSizeInFrames(stream,size);
            target=std::max(kTarget,burst+240);
            LOG("[audio] AAudio burst=%d, buffer=%d, target=%d",burst,actual,target.load());
            r=AAudioStream_requestStart(stream);
        }
        if(r!=AAUDIO_OK){
            LOG("[audio] retry output: %s",AAudio_convertResultToText(r));
            std::this_thread::sleep_for(std::chrono::milliseconds(600));
            continue;
        }
        ready=true;
        routeVersion.wait(v);
    }
}
#endif
}  // namespace

void init() {
    if (g_started.exchange(true)) return;
    if (const char* p = getenv("TPHD_AUDIO_DUMP")) {
        g_dump = fopen(p, "wb");
        if (g_dump) {
            write_wav_header();
            fseek(g_dump, 44, SEEK_SET);
        }
    }
    if (getenv("TPHD_NO_AUDIO")) return;

#if defined(__APPLE__) && !defined(TPHD_SDL_HOST)
    AudioComponentDescription desc{};
    desc.componentType = kAudioUnitType_Output;
    desc.componentSubType = kAudioUnitSubType_DefaultOutput;
    desc.componentManufacturer = kAudioUnitManufacturer_Apple;
    AudioComponent comp = AudioComponentFindNext(nullptr, &desc);
    if (!comp || AudioComponentInstanceNew(comp, &g_unit) != noErr) {
        LOG("[audio] no output device");
        g_unit = nullptr;
        return;
    }
    AudioStreamBasicDescription fmt{};
    fmt.mSampleRate = kRate;
    fmt.mFormatID = kAudioFormatLinearPCM;
    fmt.mFormatFlags = kAudioFormatFlagIsSignedInteger | kAudioFormatFlagIsPacked;
    fmt.mChannelsPerFrame = 2;
    fmt.mBitsPerChannel = 16;
    fmt.mFramesPerPacket = 1;
    fmt.mBytesPerFrame = 4;
    fmt.mBytesPerPacket = 4;
    AudioUnitSetProperty(g_unit, kAudioUnitProperty_StreamFormat, kAudioUnitScope_Input, 0, &fmt, sizeof fmt);
    AURenderCallbackStruct cb{render, nullptr};
    AudioUnitSetProperty(g_unit, kAudioUnitProperty_SetRenderCallback, kAudioUnitScope_Input, 0, &cb, sizeof cb);
    // debug: TPHD_AUDIO_VOLUME=0..1 scales the device volume (e.g. silent tests of the real output path)
    if (const char* v = getenv("TPHD_AUDIO_VOLUME"))
        AudioUnitSetParameter(g_unit, kHALOutputParam_Volume, kAudioUnitScope_Global, 0, (AudioUnitParameterValue)atof(v), 0);
    if (AudioUnitInitialize(g_unit) != noErr || AudioOutputUnitStart(g_unit) != noErr) {
        LOG("[audio] failed to start output unit");
        return;
    }
    LOG("[audio] CoreAudio output started (48 kHz stereo)");
#elif defined(__ANDROID__)
    if(const char* v=getenv("TPHD_AUDIO_VOLUME"))volume=std::clamp(float(atof(v)),0.f,1.f);
    SDL_AddEventWatch(lifecycle,nullptr);
    std::thread(routeWorker).detach();
#else
    if(!SDL_InitSubSystem(SDL_INIT_AUDIO)){LOG("[audio] SDL audio initialization: %s",SDL_GetError());return;}
    SDL_AudioSpec spec{SDL_AUDIO_S16,2,kRate};
    g_unit=SDL_OpenAudioDeviceStream(SDL_AUDIO_DEVICE_DEFAULT_PLAYBACK,&spec,render,nullptr);
    if(!g_unit){LOG("[audio] no output device: %s",SDL_GetError());return;}
    if(const char* v=getenv("TPHD_AUDIO_VOLUME"))SDL_SetAudioStreamGain(g_unit,(float)atof(v));
    if(!SDL_ResumeAudioStreamDevice(g_unit)){LOG("[audio] failed to start: %s",SDL_GetError());SDL_DestroyAudioStream(g_unit);g_unit=nullptr;return;}
    LOG("[audio] SDL output started (48 kHz stereo)");
#endif
}

void push(const int16_t* stereo, int frames) {
    if (g_dump) {
        fwrite(stereo, 4, frames, g_dump);
        g_dump_frames += frames;
        if (g_dump_frames % kRate < (uint32_t)frames) write_wav_header();  // keep the file valid about once a second
    }
#ifdef __ANDROID__
    if (!ready) return;
#else
    if (!g_unit) return;
#endif
    uint32_t w = g_write.load(std::memory_order_relaxed), r = g_read.load(std::memory_order_acquire);
    if (w - r + frames > kCapacity) {  // device stalled: drop rather than overwrite
        g_dropped += frames;
        return;
    }
    for (int i = 0; i < frames; i++) {
        uint32_t idx = (w + i) & (kCapacity - 1);
        g_ring[idx * 2] = stereo[i * 2];
        g_ring[idx * 2 + 1] = stereo[i * 2 + 1];
    }
    g_write.store(w + frames, std::memory_order_release);
}

uint32_t dump_frames() { return g_dump_frames; }

int buffered_frames() {
#ifdef __ANDROID__
    if (!ready) return target.load();
#else
    if (!g_unit) return kTarget;
#endif
    return (int)(g_write.load(std::memory_order_acquire) - g_read.load(std::memory_order_acquire));
}

int target_frames() {
#ifdef __ANDROID__
    return target.load();
#else
    return kTarget;
#endif
}

void flush() { g_flush = true; }

void stats(uint64_t& underrun, uint64_t& dropped) {
    underrun = g_underrun;
    dropped = g_dropped;
}

}  // namespace audio
