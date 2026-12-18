#include <jni.h>
#include "llama.h"
#include <memory>
#include <vector>
#include <string>
#include <mutex>
#include <limits>
#include <sstream>
#include <algorithm>

// Compare first tokens of English school subjects, disambiguating shared prefixes. Never generate or rewrite homework content.
static int classify(const char *path, const std::string &prompt, const std::string &options) {
    static std::once_flag init;
    std::call_once(init, []{llama_backend_init();});
    auto mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    std::unique_ptr<llama_model, decltype(&llama_model_free)> model(
        llama_model_load_from_file(path,mp), llama_model_free);
    if (!model) return -1;
    auto vocab = llama_model_get_vocab(model.get());
    std::vector<llama_token> ids(512);
    int n = llama_tokenize(vocab,prompt.data(),prompt.size(),ids.data(),ids.size(),false,true);
    if (n<=0) return -1;
    auto cp = llama_context_default_params();
    cp.n_ctx=512;
    cp.n_batch=512;
    cp.n_ubatch=64;
    cp.n_threads=3;
    cp.n_threads_batch=3;
    std::unique_ptr<llama_context, decltype(&llama_free)> ctx(
        llama_init_from_model(model.get(),cp), llama_free);
    if (!ctx || llama_decode(ctx.get(),llama_batch_get_one(ids.data(),n))) return -1;
    std::istringstream labels(options);
    std::string label;
    std::vector<std::pair<int,std::vector<llama_token>>> paths;
    int index=0;
    while(std::getline(labels,label)){
        for(int variant=0;variant<2;++variant){
            std::string word=" "+label;
            if(variant) word[1]=std::toupper(word[1]);
            std::vector<llama_token> path(32);
            int k=llama_tokenize(vocab,word.c_str(),word.size(),path.data(),path.size(),false,false);
            if(k>0){path.resize(k);paths.emplace_back(index,path);}
        }
        ++index;
    }
    for(size_t depth=0;depth<8 && !paths.empty();++depth){
        auto logits=llama_get_logits_ith(ctx.get(),-1);
        if(!logits)return -1;
        float score=-std::numeric_limits<float>::infinity();
        llama_token selected=-1;
        for(auto &entry:paths){
            if(depth>=entry.second.size())return entry.first;
            auto id=entry.second[depth];
            if(logits[id]>score){score=logits[id];selected=id;}
        }
        paths.erase(std::remove_if(paths.begin(),paths.end(),[&](const auto &entry){
            return entry.second[depth]!=selected;
        }),paths.end());
        if(paths.empty())return -1;
        if(paths.front().first==paths.back().first)return paths.front().first;
        if(llama_decode(ctx.get(),llama_batch_get_one(&selected,1)))return -1;
    }
    return -1;
}
extern "C" JNIEXPORT jint JNICALL Java_ru_doska_Brain_predict(
    JNIEnv *env,jclass,jstring file,jstring input,jstring options){
    const char *path=env->GetStringUTFChars(file,nullptr);
    const char *text=env->GetStringUTFChars(input,nullptr);
    const char *names=env->GetStringUTFChars(options,nullptr);
    int result=-1;
    try {result=classify(path,text,names);} catch(...) {}
    env->ReleaseStringUTFChars(input,text);
    env->ReleaseStringUTFChars(options,names);
    env->ReleaseStringUTFChars(file,path);
    return result;
}
