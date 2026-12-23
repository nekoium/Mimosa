#include <stdint.h>
#include <bzlib.h>
void *loadRecognizer(const char *directory);
char *recognize(void *recognizer, const float *samples, int32_t count);
void releaseRecognizer(void *recognizer);
