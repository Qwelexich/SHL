#include "school.hpp"
using namespace school;
constexpr uint32_t MAGIC=0x314b5344; // DSK1
static int quantized(float value,int maxInt){
    return clamp(int(nearbyintf(value)),-maxInt,maxInt);
}
int main(int argc,char**argv){
    if(argc!=4){cerr<<"pack model.f32 model.dsk 4|8\n";return 1;}
    FILE* f=openOrThrow(argv[1],"rb");
    uint32_t raw[4];readMany(f,raw,4);
    if(raw[0]!=0x314e5344||raw[3]!=C)throw runtime_error("invalid input");
    const int bits=stoi(argv[3]),n=raw[1],d=raw[2];
    if((bits!=4&&bits!=8)||d<8||d%8||d>2048||n<1000||n>5000000)return 2;
    vector<uint64_t>keys(n);vector<float>coef(n),head((C+1)*d);
    readMany(f,keys.data(),n);readMany(f,coef.data(),n);
    if(!is_sorted(keys.begin(),keys.end())||keys.back()>>63)throw runtime_error("invalid keys");
    const auto matrix=ftello(f);
    if(fseeko(f,int64_t(n)*d*4,SEEK_CUR))throw runtime_error("seek error");
    readMany(f,head.data(),head.size());
    if(fgetc(f)!=EOF||fseeko(f,matrix,SEEK_SET))throw runtime_error("incorrect model length");
    const uint32_t stride=4+d*bits/8;
    uint32_t header[16]={MAGIC,1,(uint32_t)bits,(uint32_t)n,(uint32_t)d,C,1,stride,16};
    vector<uint32_t> prefix((1<<16)+1,0);
    for(auto k:keys)++prefix[(k>>47)+1];
    for(size_t i=1;i<prefix.size();++i)prefix[i]+=prefix[i-1];
    string path=argv[2];auto tmp=path+".tmp";
    FILE*out=openOrThrow(tmp,"wb");
    writeMany(out,header,16);writeMany(out,prefix.data(),prefix.size());
    writeMany(out,keys.data(),n);writeMany(out,coef.data(),n);writeMany(out,head.data(),head.size());
    const int qmax=(1<<(bits-1))-1;
    double sum=0,sse=0;
    vector<uint8_t> codes(stride-4);vector<float> w(d);
    for(int id=0;id<n;++id){
        readMany(f,w.data(),d);
        float amax=0;
        for(float v:w)amax=max(amax,fabsf(v));
        if(!(amax>0&&amax<1e10f))throw runtime_error("empty or invalid embedding");
        // Fit a positive scale by alternating nearest-code assignment and least squares.
        float scale=amax/qmax;
        if(bits==4)for(int iter=0;iter<3;iter++){
            float inv=1.f/scale,xy=0,xx=0;
            for(float v:w){int q=quantized(v*inv,qmax);xy+=q*v;xx+=q*q;}
            scale=xy/xx;
        }
        float inv=1.f/scale,energy=0,err=0;
        for(int j=0;j<d;j++){
            float v=w[j];int q=quantized(v*inv,qmax);
            float e=q*scale-v;
            energy+=v*v;err+=e*e;
            if(bits==8)codes[j]=uint8_t(q+128);
            else if(j%2==0)codes[j/2]=uint8_t(q+8);
            else codes[j/2]|=uint8_t((q+8)<<4);
        }
        sum+=energy;sse+=err;
        writeMany(out,&scale,1);writeMany(out,codes.data(),codes.size());
    }
    cout<<"dsk bytes="<<ftello(out)<<" parameters="<<size_t(n+1+C)*d<<" bits="<<bits<<" relative_rmse="<<sqrt(sse/sum)<<endl;
    if(fclose(f)||fclose(out)||rename(tmp.c_str(),path.c_str()))throw runtime_error("save failed");
    return 0;
}
