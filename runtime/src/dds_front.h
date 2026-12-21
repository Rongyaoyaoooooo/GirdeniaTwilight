#pragma once
#include <atomic>
namespace dds {
inline std::atomic<unsigned> front{0}, selection{0};
inline std::atomic<bool> dual{false}, storySave{false};
inline std::atomic<unsigned> choice{255};
inline thread_local bool prompt=false, collection=false;

}
