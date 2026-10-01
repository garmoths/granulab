#pragma once
#include <cstdint>

namespace oboe {

enum class AudioFormat {
    Invalid = 0,
    Unspecified = 1,
    I16 = 2,
    Float = 3
};

enum class DataCallbackResult {
    Continue = 0,
    Stop = 1
};

enum class Direction { Output };
enum class ChannelCount { Stereo };
enum class PerformanceMode { LowLatency };
enum class SharingMode { Shared };
enum class Usage { Media };
enum class ContentType { Music };
enum class Result { OK, Error };

inline const char* convertToText(Result) { return "MockResult"; }

class AudioStreamDataCallback {
public:
    virtual ~AudioStreamDataCallback() = default;
    virtual DataCallbackResult onAudioReady(
            class AudioStream *audioStream,
            void *audioData,
            int32_t numFrames) = 0;
};

class AudioStreamErrorCallback {
public:
    virtual ~AudioStreamErrorCallback() = default;
    virtual void onErrorAfterClose(class AudioStream*, Result) {}
};

class BufferSizeResult {
public:
    explicit BufferSizeResult(int32_t value) : value_(value) {}
    explicit operator bool() const { return true; }
    int32_t value() const { return value_; }
    Result error() const { return Result::OK; }
private:
    int32_t value_;
};

class AudioStream {
public:
    virtual ~AudioStream() = default;
    virtual int getSampleRate() const { return 48000; }
    virtual AudioFormat getFormat() const { return AudioFormat::Float; }
    virtual int32_t getFramesPerBurst() const { return 192; }
    virtual int32_t getBufferSizeInFrames() const { return 384; }
    virtual BufferSizeResult setBufferSizeInFrames(int32_t size) { return BufferSizeResult(size); }
    virtual void requestStop() {}
    virtual Result requestStart() { return Result::OK; }
    virtual void close() {}
};

class AudioStreamBuilder {
public:
    AudioStreamBuilder() {}
    AudioStreamBuilder* setDirection(Direction) { return this; }
    AudioStreamBuilder* setPerformanceMode(PerformanceMode) { return this; }
    AudioStreamBuilder* setSharingMode(SharingMode) { return this; }
    AudioStreamBuilder* setFormat(AudioFormat) { return this; }
    AudioStreamBuilder* setChannelCount(ChannelCount) { return this; }
    AudioStreamBuilder* setDataCallback(AudioStreamDataCallback*) { return this; }
    AudioStreamBuilder* setErrorCallback(AudioStreamErrorCallback*) { return this; }
    AudioStreamBuilder* setUsage(Usage) { return this; }
    AudioStreamBuilder* setContentType(ContentType) { return this; }
    
    template<typename T>
    Result openStream(T& streamPtr) { 
        streamPtr.reset(new AudioStream());
        return Result::OK; 
    }
};

} // namespace oboe
