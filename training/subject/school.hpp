#pragma once
#include <algorithm>
#include <array>
#include <cassert>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <cstdlib>
#include <iostream>
#include <iomanip>
#include <string>
#include <stdexcept>
#include <vector>
namespace school {
using namespace std;
constexpr int C=20;
constexpr int OTHER=C-1;
template<class T> void readMany(FILE*f,T*b,size_t n){
    if(n&&fread(b,sizeof(T),n,f)!=n) throw runtime_error("truncated file");
}
template<class T> void writeMany(FILE*f,const T*b,size_t n){
    if(n&&fwrite(b,sizeof(T),n,f)!=n) throw runtime_error("write error");
}
inline FILE* openOrThrow(const string&name,const char*mode){
    FILE*f=fopen(name.c_str(),mode);
    if(!f)throw runtime_error("cannot open "+name);
    return f;
}
struct Example {
    uint32_t offset;
    uint16_t length;
    uint8_t y,kind,part;
};
struct Dataset {
    uint32_t docs,n;
    vector<uint64_t>keys;
    vector<uint32_t>freq;
    vector<Example> samples;
    vector<int> idx;
    vector<uint32_t> train;
    array<int,C> counts{};
    explicit Dataset(const string& path){
        FILE*f=openOrThrow(path,"rb");uint32_t h[3];readMany(f,h,3);
        if(h[0]!=0x31525343||!h[1]||!h[2]||h[2]>5000000)throw runtime_error("bad header");
        docs=h[1];n=h[2];keys.resize(n);freq.resize(n);
        readMany(f,keys.data(),n);readMany(f,freq.data(),n);
        if(!is_sorted(keys.begin(),keys.end())||keys.back()>>63)throw runtime_error("bad keys");
        idx.reserve(100000000);samples.reserve(docs*2);
        while(fread(h,4,2,f)==2){
            auto y=uint8_t(h[0]&255),p=uint8_t(h[0]>>8),k=uint8_t(h[0]>>16);
            if(y>=C||p>4||k>8||h[1]>=5000)throw runtime_error("bad example");
            size_t off=idx.size();
            if(!p){counts[y]++;train.push_back(samples.size());}
            samples.push_back({(uint32_t)off,(uint16_t)h[1],y,k,p});
            idx.resize(off+h[1]);readMany(f,idx.data()+off,h[1]);
            if(h[1]&&uint32_t(idx.back())>=n)throw runtime_error("invalid id");
        }
        fclose(f);if(train.size()!=docs)throw runtime_error("mismatched training counts");
    }
};
// A reproducible random stream, independent of platform-specific std::uniform_real_distribution.
struct Random {
    uint64_t state;
    uint32_t next(){
        uint64_t x=state;
        x^=x>>12;x^=x<<25;x^=x>>27;state=x;
        return uint32_t((x*2685821657736338717ULL)>>32);
    }
    float uniform(){return float(next()>>8)*(1.f/8388608.f)-1.f;}
    template<class T>void shuffle(vector<T>&v){
        for(size_t i=v.size();i>1;i--)swap(v[i-1],v[next()%i]);
    }
};
struct Settings {
    int width=128;
    int epochs=5;
    float rate=0.16f,output=0.013f,adaptive=0.8f,smooth=0.008f,imbalance=0.25f;
    float idf=0.55f,phrase=1,chars=1,seedBoost=1;
    uint64_t seed=7123957;
};
// Feature bag -> trainable hidden bias -> smooth, saturating nonlinearity -> softmax.
// Embeddings, bias and output projection are initialized together, from noise only.
struct Net {
    Dataset& data;
    Settings spec;
    int d,n;
    vector<float> w,coef,acc,h,z,grad,x;
    vector<uint32_t> updates;
    array<float,C> weight{};
    array<float,C> logits{},prob{};
    uint64_t examples=0;
    explicit Net(Dataset& ds, Settings s):data(ds),spec(s),d(s.width),n(ds.n),
      w(size_t(n+1+C)*d),coef(n),acc(n+1),h(d),z(d),grad(d),x(5000),updates(n+1){
        float gain[]={3.2f,2.4f,0.54f*s.chars,0.88f*s.chars,1.8f*s.phrase,
                      1.65f*s.phrase,0.52f*s.phrase,1.1f*s.phrase};
        for(int i=0;i<n;++i){
            float rarity=logf((ds.docs+1.f)/(ds.freq[i]+1.f));
            coef[i]=gain[ds.keys[i]>>60]*powf(0.06f+rarity/9.f,s.idf);
        }
        for(int j=0;j<C;++j)
            weight[j]=clamp(powf(ds.docs/(C*max(1.f,float(ds.counts[j]))),s.imbalance),0.50f,2.5f);
        init(false);
    }
    float* row(int i){return w.data()+size_t(i)*d;}
    size_t init(bool compare){
        Random gen{spec.seed};size_t changed=0;
        float projection=sqrtf(3.f/d);
        for(int i=0;i<n+1+C;i++){
            const float scale=i<=n?0.0007f:projection;
            float*r=row(i);
            for(int j=0;j<d;j++){
                float value=gen.uniform()*scale;
                if(compare)changed+=r[j]!=value;else r[j]=value;
            }
        }
        return changed;
    }
    float forward(const Example&e){
        const int* ids=data.idx.data()+e.offset;
        float sq=0.f;
        for(int i=0;i<e.length;i++){float a=coef[ids[i]];x[i]=a;sq+=a*a;}
        float inv=sq>0.f?1.f/sqrtf(sq):0;
        std::copy(row(n),row(n)+d,h.begin());
        for(int i=0;i<e.length;++i){
            float a=(x[i]*=inv);float*v=row(ids[i]);
            for(int j=0;j<d;++j)h[j]+=a*v[j];
        }
        for(int j=0;j<d;++j)z[j]=h[j]/sqrtf(1.f+h[j]*h[j]);
        for(int k=0;k<C;k++){
            const float* v=row(n+1+k);float score=0.f;
            for(int j=0;j<d;++j)score+=z[j]*v[j];
            logits[k]=score;
        }
        float top=*max_element(logits.begin(),logits.end()),den=0.f;
        for(int k=0;k<C;k++)den+=(prob[k]=expf(logits[k]-top));
        for(auto&v:prob)v/=den;
        return top+logf(den)-logits[e.y];
    }
    // Backpropagation for one sparse observation. All active input rows are updated.
    void backward(const Example&e,float decay){
        fill(grad.begin(),grad.end(),0.f);
        float mult=weight[e.y]*decay;
        if(e.kind<=1)mult*=1.24f;
        if(e.kind==4)mult*=spec.seedBoost;
        for(int k=0;k<C;k++){
            float r=prob[k]-((k==e.y?1.f-spec.smooth:0.f)+spec.smooth/C);
            float* v=row(n+1+k);
            float lr=r*spec.output*mult;
            for(int j=0;j<d;++j){
                grad[j]+=r*v[j];
                v[j]-=lr*z[j];
            }
        }
        float norm=0;
        for(int j=0;j<d;++j){
            float inv=1.f/sqrtf(1.f+h[j]*h[j]);
            float a=(grad[j]*=inv*inv*inv);
            norm+=a*a;
        }
        // Per-row AdaGrad-like preconditioning avoids allocating another 6 GB of moments.
        const int*ids=data.idx.data()+e.offset;
        const float base=spec.rate*mult;
        for(int i=0;i<=e.length;i++){
            const int id=i<e.length?ids[i]:n;
            const float a=i<e.length?x[i]:0.075f;
            ++updates[id];
            acc[id]+=a*a*norm;
            const float lr=base*a/sqrtf(1.f+spec.adaptive*acc[id]);
            float*v=row(id);
            for(int j=0;j<d;++j)v[j]-=lr*grad[j];
        }
        examples++;
    }
};
struct Metric {
    uint32_t table[C][C]={};double loss=0;uint32_t count=0,correct=0;
    void add(int y,int pred,float value){
        count++;correct+=y==pred;table[y][pred]++;loss+=value;
    }
    double f1()const{
        int groups=0;double sum=0;
        for(int y=0;y<C;y++){
            int t=0,p=0;
            for(int j=0;j<C;j++){t+=table[y][j];p+=table[j][y];}
            if(t){groups++;sum+=2.*table[y][y]/(p+t);}
        }
        return groups?sum/groups:0;
    }
    void report(const string& part)const{
        if(!count)return;
        cout<<part<<" n="<<count<<" acc="<<double(correct)/count<<" macro_f1="<<f1()<<" nll="<<loss/count<<"\n";
    }
};
inline double evaluate(Net&m,int partition,FILE*output=nullptr){
    Metric total,kind[9];
    for(size_t k=0;k<m.data.samples.size();k++){
        const auto&e=m.data.samples[k];if(e.part!=partition)continue;
        float value=m.forward(e);
        int pred=max_element(m.logits.begin(),m.logits.end())-m.logits.begin();
        total.add(e.y,pred,value);kind[e.kind].add(e.y,pred,value);
        if(output){
            fprintf(output,"%zu\t%d\t%d\t%d\t%u",k,int(e.part),int(e.kind),int(e.y),unsigned(e.length));
            for(auto z:m.logits)fprintf(output,"\t%.8g",z);
            fputc('\n',output);
        }
    }
    total.report("part="+to_string(partition));
    const char* labels[]={"title","topic","question","excerpt","seed","short","noise","independent","control"};
    for(int k=0;k<9;k++)kind[k].report(labels[k]);
    cout<<flush;return total.f1();
}
}
