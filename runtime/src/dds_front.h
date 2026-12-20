#pragma once
#include <atomic>
namespace dds {
inline std::atomic<unsigned> front{0}, selection{0};
inline std::atomic<bool> dual{false};
inline thread_local bool prompt=false, collection=false;

}
