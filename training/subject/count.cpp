#include <algorithm>
#include <cassert>
#include <iostream>
#include <vector>
#include <cstdio>
#include <cstdint>
#include <cstdlib>
using namespace std;
using K=uint64_t;
struct Pair { K hash; uint32_t df; };
int main(int argc,char**argv){
 vector<K> a; a.reserve(120000000);
 FILE*f=fopen(argv[1],"rb"); assert(f);
 uint32_t v[2];uint64_t docs=0;
 while(fread(v,4,2,f)==2){
    assert(v[1]<5000);
    if((v[0]&0xff00)==0){
        size_t z=a.size();a.resize(z+v[1]);
        if(fread(&a[z],8,v[1],f)!=v[1])abort();
        docs++;
    }else fseek(f,v[1]*8,SEEK_CUR);
 }
 fclose(f);
 sort(a.begin(),a.end());size_t hist[8][7]={};
 vector<Pair> vals;
 for(size_t i=0,j;i<a.size();i=j){
    for(j=i+1;j<a.size()&&a[j]==a[i];++j){}
    size_t cnt=j-i;auto type=a[i]>>60;
    for(int z=0;z<7;z++)if(cnt>=(1u<<z))hist[type][z]++;
    vals.push_back({a[i],(uint32_t)cnt});
 }
 cerr<<"docs "<<docs<<" total "<<a.size()<<" distinct "<<vals.size()<<endl;
 for(int k=0;k<8;k++){cerr<<k;for(auto u:hist[k])cerr<<" "<<u;cerr<<endl;}
 f=fopen(argv[2],"wb");assert(f);
 fwrite(&docs,8,1,f);
 for(auto &t:vals){fwrite(&t.hash,8,1,f);fwrite(&t.df,4,1,f);}
 return fclose(f);
}
