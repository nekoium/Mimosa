#include "Native.h"
#include <sherpa-onnx/c-api/c-api.h>
#include <string.h>
#include <limits.h>

void *loadRecognizer(const char *directory) {
    char conv[PATH_MAX], encoder[PATH_MAX], decoder[PATH_MAX], tokenizer[PATH_MAX];
    if (strlen(directory) + 32 >= PATH_MAX) return NULL;
    snprintf(conv, sizeof conv, "%s/conv_frontend.onnx", directory);
    snprintf(encoder, sizeof encoder, "%s/encoder.int8.onnx", directory);
    snprintf(decoder, sizeof decoder, "%s/decoder.int8.onnx", directory);
    snprintf(tokenizer, sizeof tokenizer, "%s/tokenizer", directory);
    SherpaOnnxOfflineRecognizerConfig config = {0};
    config.feat_config.sample_rate = 16000;
    config.feat_config.feature_dim = 80;
    config.model_config.provider = "cpu";
    config.model_config.num_threads = 3;
    config.model_config.qwen3_asr = (SherpaOnnxOfflineQwen3ASRModelConfig){
        .conv_frontend = conv, .encoder = encoder, .decoder = decoder, .tokenizer = tokenizer,
        .max_total_len = 512, .max_new_tokens = 256, .top_p = 0.8, .seed = 42
    };
    return (void *)SherpaOnnxCreateOfflineRecognizer(&config);
}

char *recognize(void *recognizer, const float *samples, int32_t count) {
    const SherpaOnnxOfflineStream *stream = SherpaOnnxCreateOfflineStream(recognizer);
    if (!stream) return NULL;
    SherpaOnnxAcceptWaveformOffline(stream, 16000, samples, count);
    SherpaOnnxDecodeOfflineStream(recognizer, stream);
    const SherpaOnnxOfflineRecognizerResult *result = SherpaOnnxGetOfflineStreamResult(stream);
    char *text = NULL;
    if (result) {
        if (result->text) text = strdup(result->text);
        SherpaOnnxDestroyOfflineRecognizerResult(result);
    }
    SherpaOnnxDestroyOfflineStream(stream);
    return text;
}

void releaseRecognizer(void *recognizer) {
    SherpaOnnxDestroyOfflineRecognizer(recognizer);
}
