#include "school.hpp"
using namespace school;
int main(int argc,char**argv){
    if(argc!=2)return 2;
    Settings s;s.width=32;s.imbalance=0;s.adaptive=0;s.smooth=0;s.rate=s.output=1;
    Dataset ds(argv[1]);Net m(ds,s);
    Example example{};
    for(auto i:ds.train)if(ds.samples[i].length>5){example=ds.samples[i];break;}
    if(!example.length)return 3;
    example.kind=3;
    for(int j=0;j<m.d;j++)m.row(m.n)[j]+=0.025f*(j-15);
    auto before=m.w;
    m.forward(example);m.backward(example,1);
    auto after=m.w;m.w=before;
    float worst=0;
    for(int id:{ds.idx[example.offset],ds.idx[example.offset+1],m.n,m.n+1+example.y,m.n+1+(example.y+1)%C}){
        for(int j=0;j<m.d;j++){
            size_t k=size_t(id)*m.d+j;
            float a=before[k],diff=0.005f;
            m.w[k]=a+diff;float plus=m.forward(example);
            m.w[k]=a-diff;float minus=m.forward(example);m.w[k]=a;
            float analytical=(before[k]-after[k])/(id==m.n?0.075f:1.f);
            float numeric=(plus-minus)/(2*diff);
            worst=max(worst,fabsf(analytical-numeric));
        }
    }
    cout<<"160 gradient checks: max absolute error "<<worst<<"\n";
    return worst<0.00015f?0:4;
}
