#ifndef RING_BUFFER_H
#define RING_BUFFER_H

#include <atomic>
#include <vector>

class RingBuffer {
public:
    RingBuffer(int capacity) : mCapacity(capacity), mBuffer(capacity) {
        mWriteIndex.store(0);
        mReadIndex.store(0);
    }

    bool write(const float* data, int numFrames) {
        // Simple lock-free write (Single Producer, Single Consumer)
        int writeIdx = mWriteIndex.load(std::memory_order_relaxed);
        int readIdx = mReadIndex.load(std::memory_order_acquire);
        
        int availableWrite = readIdx - writeIdx - 1;
        if (availableWrite < 0) {
            availableWrite += mCapacity;
        }

        if (availableWrite < numFrames * 2) {
            return false; // Not enough space (2 channels)
        }

        int itemsToWrite = numFrames * 2;
        for (int i = 0; i < itemsToWrite; ++i) {
            mBuffer[writeIdx] = data[i];
            writeIdx = (writeIdx + 1) % mCapacity;
        }

        mWriteIndex.store(writeIdx, std::memory_order_release);
        return true;
    }

    int read(float* data, int maxFrames) {
        int readIdx = mReadIndex.load(std::memory_order_relaxed);
        int writeIdx = mWriteIndex.load(std::memory_order_acquire);
        
        int availableRead = writeIdx - readIdx;
        if (availableRead < 0) {
            availableRead += mCapacity;
        }

        int framesToRead = availableRead / 2;
        if (framesToRead > maxFrames) {
            framesToRead = maxFrames;
        }

        int itemsToRead = framesToRead * 2;
        for (int i = 0; i < itemsToRead; ++i) {
            data[i] = mBuffer[readIdx];
            readIdx = (readIdx + 1) % mCapacity;
        }

        mReadIndex.store(readIdx, std::memory_order_release);
        return framesToRead;
    }

    void reset() {
        mWriteIndex.store(0);
        mReadIndex.store(0);
    }

private:
    int mCapacity;
    std::vector<float> mBuffer;
    std::atomic<int> mWriteIndex;
    std::atomic<int> mReadIndex;
};

#endif
