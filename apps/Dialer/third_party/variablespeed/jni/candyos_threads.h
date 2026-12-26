/*
 * Copyright (C) 2026 The CandyOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// CandyOS: the parts of libutils' <utils/threads.h> this engine uses, on the C++
// standard library, so it builds with the NDK. libutils is not available to apps.

#ifndef CANDYOS_THREADS_H_
#define CANDYOS_THREADS_H_

#include <condition_variable>
#include <mutex>

namespace android {

class Mutex {
 public:
  Mutex() {}
  void lock() { mutex_.lock(); }
  void unlock() { mutex_.unlock(); }

  class Autolock {
   public:
    explicit Autolock(Mutex& mutex) : lock_(mutex.mutex_) {}
   private:
    std::lock_guard<std::mutex> lock_;
  };

 private:
  friend class Condition;
  std::mutex mutex_;
  Mutex(const Mutex&) = delete;
  Mutex& operator=(const Mutex&) = delete;
};

class Condition {
 public:
  // Like libutils: the caller holds the mutex.
  void wait(Mutex& mutex) {
    std::unique_lock<std::mutex> lock(mutex.mutex_, std::adopt_lock);
    cond_.wait(lock);
    lock.release();
  }
  void signal() { cond_.notify_one(); }
  void broadcast() { cond_.notify_all(); }

 private:
  std::condition_variable cond_;
};

}  // namespace android

#endif  // CANDYOS_THREADS_H_
