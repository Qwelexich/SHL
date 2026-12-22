// Build a vocabulary *only* from training lessons, then cache the sparse input.
// All files use little endian. Document frequencies decide inclusion, never labels.
#include <algorithm>
#include <array>
#include <cassert>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <iostream>
#include <vector>
#include <stdexcept>
using namespace std;
struct Candidate {
    uint64_t key;
    uint32_t count;
    float priority;
};
template<class T> void save(FILE*f, const T* b, size_t n){
    if(n && fwrite(b,sizeof(T),n,f)!=n) throw runtime_error("write error");
}
int main(int argc,char**argv){
    if(argc!=5){cerr<<"usage: prepare in.counts in.bin out.csr vocabulary_size\n";return 1;}
    FILE* f=fopen(argv[1],"rb"); assert(f);
    uint64_t docs, key;
    uint32_t df;
    if(fread(&docs,8,1,f)!=1||!docs)return 2;
    vector<Candidate> all;
    all.reserve(5000000);
    // Relative preference for words, stems and contiguous segments over sparser pairs.
    const float prior[]={9,12,1.1,2.4,1.7,1.75,0.44,0.8};
    while(fread(&key,8,1,f)){
        if(fread(&df,4,1,f)!=1||!df||df>docs||(key>>60)>=8)return 3;
        if(df>=2)all.push_back({key,df,df*prior[key>>60]});
    }
    fclose(f);
    const size_t n=stoull(argv[4]);
    if(n>all.size()||n<1000)throw runtime_error("insufficient observed features");
    auto order=[](const auto&a,const auto&b){return a.priority>b.priority||(a.priority==b.priority&&a.key<b.key);};
    nth_element(all.begin(),all.begin()+n,all.end(),order);all.resize(n);
    sort(all.begin(),all.end(),[](auto&a,auto&b){return a.key<b.key;});
    vector<uint64_t>keys;vector<uint32_t>freq;
    array<int,8> by{};
    for(auto&t:all){keys.push_back(t.key);freq.push_back(t.count);by[t.key>>60]++;}
    cerr<<"vocabulary:";for(int a:by)cerr<<" "<<a;cerr<<" min_df="<<*min_element(freq.begin(),freq.end())<<"\n";
    // Prefix table bounds the search for each feature even for millions of keys.
    constexpr int shift=63-20;
    vector<int> prefix((1<<20)+1,0);
    for(auto k:keys)++prefix[(k>>shift)+1];
    for(size_t i=1;i<prefix.size();++i)prefix[i]+=prefix[i-1];
    f=fopen(argv[2],"rb");assert(f);
    FILE*out=fopen(argv[3],"wb");assert(out);
    uint32_t header[]={0x31525343,(uint32_t)docs,(uint32_t)n};
    save(out,header,3);save(out,keys.data(),n);save(out,freq.data(),n);
    size_t cnt=0,total=0,z=0;
    uint32_t h[2],indices[5000];
    uint64_t input[5000];
    while(fread(h,4,2,f)==2){
        if(h[1]>5000||fread(input,8,h[1],f)!=h[1])return 4;
        int j=0;
        for(uint32_t i=0;i<h[1];i++){
            auto k=input[i];uint64_t p=k>>shift;
            auto last=keys.begin()+prefix[p+1];
            auto it=lower_bound(keys.begin()+prefix[p],last,k);
            if(it!=last&&*it==k)indices[j++]=it-keys.begin();
        }
        cnt++;total+=j;z+=j==0;h[1]=j;
        save(out,h,2);save(out,indices,j);
    }
    cerr<<"rows="<<cnt<<" occurrences="<<total<<" empty="<<z<<"\n";
    fclose(f);return fclose(out);
}
