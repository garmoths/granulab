#pragma once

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

class AudioStream {
public:
    virtual ~AudioStream() = default;
    virtual int getSampleRate() const { return 48000; }
    virtual AudioFormat getFormat() const { return AudioFormat::Float; }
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
    AudioStreamBuilder* setUsage(Usage) { return this; }
    AudioStreamBuilder* setContentType(ContentType) { return this; }
    
    template<typename T>
    Result openStream(T& streamPtr) { 
        // Dummy implementation to avoid "no viable conversion" error
        return Result::OK; 
    }
};

} // namespace oboe
