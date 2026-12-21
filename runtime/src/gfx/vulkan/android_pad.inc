// Included inside gfxvk. Java owns the view. Only the graphics thread touches
// Vulkan handles, and retains the old window until GPU use has drained.
static std::mutex padLock;
static ANativeWindow *requestedPad, *activePad;
static std::atomic<bool> padChanged{false};
static int padWidth, padHeight;
static gfx::Box padBox{};
static unsigned touchLayout;
static void dimPad(bool dim){
  if(dds::blocked.load()==dim)return;
  auto env=static_cast<JNIEnv*>(SDL_GetAndroidJNIEnv());
  auto activity=static_cast<jobject>(SDL_GetAndroidActivity());
  if(!env || !activity)return;
  jclass cls=env->GetObjectClass(activity);
  auto fn=env->GetMethodID(cls,"setMenuOnTv","(Z)V");
  if(fn) {
    dds::blocked.store(dim);
    input::set_touch(false,0,0);
    env->CallVoidMethod(activity,fn,jboolean(dim));
    LOG("[dds] lower touch lock %d",int(dim));
  }
  if(env->ExceptionCheck())env->ExceptionClear();
  env->DeleteLocalRef(cls);
  env->DeleteLocalRef(activity);
}
// Preserve the last presented GamePad image during the TV menu. A request
// protects the opening fade only. The actual J2D screens own the lock.
static bool reservePad(unsigned flags) {
  static int opening=0, closing=0;
  constexpr unsigned pages=dds::Inventory|dds::Map;
  if(flags&(dds::File|dds::Title|dds::Pause|dds::Black)) opening=closing=0;
  else if(flags&dds::TvMenu) {
    opening=0;
    closing=24;
  } else if(closing) {
    // As soon as a live lower page is back, present that frame and unlock.
    if(flags&pages)closing=0;
    else --closing;
  } else if(opening) {
    --opening;
    if(opening<21 && (flags&pages))opening=0;
  } else if((flags&dds::Request) && (touchLayout&pages) && !(touchLayout&dds::Pause))
    opening=24;
  return opening || closing;
}
extern "C" JNIEXPORT void JNICALL
Java_org_girdenia_twilight_GamePad_lowerSurface(JNIEnv *env, jclass, jobject surface, jint w, jint h) {
  ANativeWindow *window = surface ? ANativeWindow_fromSurface(env,surface) : nullptr;
  std::lock_guard lock(padLock);
  if (requestedPad) ANativeWindow_release(requestedPad);
  requestedPad = window;
  padWidth = w;
  padHeight = h;
  padBox = {};
  padChanged = true;
}
extern "C" JNIEXPORT void JNICALL
Java_org_girdenia_twilight_GamePad_lowerTouch(JNIEnv *, jclass, jboolean down, jfloat x, jfloat y) {
  gfx::Box b;
  unsigned layout;
  { std::lock_guard lock(padLock); b = padBox; layout=touchLayout; }
  if (dds::blocked.load() || b.w <= 0 || b.h <= 0) { input::set_touch(false,0,0); return; }
  float tx = (x-b.x)/b.w, ty = (y-b.y)/b.h;
  bool inside=dds::hit(layout,tx,ty);
  input::set_touch(down && inside,std::clamp(tx,0.f,1.f),std::clamp(ty,0.f,1.f));
}
static void syncPadSurface() {
  if (!padChanged.exchange(false)) return;
  Screen &s = R.drc;
  ANativeWindow *next;
  int w,h;
  {
    std::lock_guard lock(padLock);
    next = requestedPad;
    if (next) ANativeWindow_acquire(next);
    w = padWidth; h = padHeight;
  }
  if (s.surface) {
    vk_check(vkDeviceWaitIdle(R.device), "lower surface idle");
    reset_present_screen(s);
    if (s.swapchain) vkDestroySwapchainKHR(R.device,s.swapchain,nullptr);
    s.swapchain = VK_NULL_HANDLE;
    vkDestroySurfaceKHR(R.instance,s.surface,nullptr);
    s.surface = VK_NULL_HANDLE;
    s.swapExtent = {};
  }
  if (activePad) ANativeWindow_release(activePad);
  activePad = next;
  s.visible = false;
  gfx::g_has_drc_window = false;
  if (!next || w<=0 || h<=0) return;
  auto create = reinterpret_cast<PFN_vkCreateAndroidSurfaceKHR>(
      vkGetInstanceProcAddr(R.instance,"vkCreateAndroidSurfaceKHR"));
  VkAndroidSurfaceCreateInfoKHR ci{VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR};
  ci.window = next;
  if (!create || create(R.instance,&ci,nullptr,&s.surface)!=VK_SUCCESS) {
    LOG("[dds] failed to create lower surface"); return;
  }
  VkBool32 ok = false;
  if (vkGetPhysicalDeviceSurfaceSupportKHR(R.physicalDevice,R.queueFamily,s.surface,&ok)!=VK_SUCCESS || !ok) {
    LOG("[dds] lower surface cannot present on the game queue"); return;
  }
  if (!s.acquired) {
    VkSemaphoreCreateInfo info{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
    vk_check(vkCreateSemaphore(R.device,&info,nullptr,&s.acquired),"lower acquire");
    vk_check(vkCreateSemaphore(R.device,&info,nullptr,&s.finished),"lower present");
  }
  s.width = w; s.height = h; s.resize = true; s.visible = true;
  gfx::g_has_drc_window = true;
  gfx::g_mode = gfx::kDrcWindow;
  gfx::g_shown = true;
  LOG("[dds] lower surface ready %dx%d",w,h);
}
