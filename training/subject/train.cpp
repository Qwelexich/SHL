#include "school.hpp"
using namespace school;
using Clock=chrono::steady_clock;
static auto start=Clock::now();
static double elapsed(){return chrono::duration<double>(Clock::now()-start).count();}
int main(int argc,char**argv){
    if(argc<5){cerr<<"train train.csr prefix width epochs [rate projection adaptive smooth imbalance idf phrase chars seedBoost seed]\n";return 1;}
    Settings s;s.width=stoi(argv[3]);s.epochs=stoi(argv[4]);
    float* params[]={&s.rate,&s.output,&s.adaptive,&s.smooth,&s.imbalance,&s.idf,&s.phrase,&s.chars,&s.seedBoost};
    for(int i=5;i<argc&&i<14;i++)*params[i-5]=stof(argv[i]);
    if(argc>14)s.seed=stoull(argv[14]);
    if(s.width<8||s.width>2048||s.width%8||s.epochs<1||s.seed==0)return 2;
    string prefix=argv[2];
    Dataset data(argv[1]);
    Net m(data,s);
    Random rng{s.seed^0x21e513ad12350489ULL};
    cout<<fixed<<setprecision(5)<<"params="<<m.w.size()<<" train="<<data.docs<<" width="<<m.d<<" vocabulary="<<m.n<<" seed="<<s.seed<<" ready="<<elapsed()<<endl;
    for(int epoch=0;epoch<s.epochs;epoch++){
        rng.shuffle(data.train);double loss=0;
        for(size_t i=0;i<data.train.size();i++){
            const Example&e=data.samples[data.train[i]];
            float progress=(epoch+float(i)/data.train.size())/s.epochs;
            float decay=0.15f+0.85f*(1.f-progress*progress);
            loss+=m.forward(e);m.backward(e,decay);
            if(m.w.size()>100000000&&i%50000==49999)
                cout<<"step="<<i+1<<" nll="<<loss/(i+1)<<" t="<<elapsed()<<endl;
        }
        cout<<"epoch="<<epoch+1<<" train_nll="<<loss/data.docs<<" time="<<elapsed()<<"\n";
        FILE*out=openOrThrow(prefix+".val.tsv","w");evaluate(m,1,out);if(fclose(out))throw runtime_error("validation write failed");
    }
    const auto minSteps=*min_element(m.updates.begin(),m.updates.end());
    if(!minSteps)throw runtime_error("unused features");
    size_t changed=m.init(true);
    cout<<"changed="<<changed<<" total="<<m.w.size()<<" min_row_updates="<<minSteps<<" max="<<*max_element(m.updates.begin(),m.updates.end())<<" samples="<<m.examples<<endl;
    if(prefix!="-"){
        FILE*f=openOrThrow(prefix+".f32.tmp","wb");
        uint32_t header[]={0x314e5344,(uint32_t)m.n,(uint32_t)m.d,C};
        writeMany(f,header,4);writeMany(f,data.keys.data(),m.n);
        writeMany(f,m.coef.data(),m.n);writeMany(f,m.w.data(),m.w.size());
        if(fclose(f)||rename((prefix+".f32.tmp").c_str(),(prefix+".f32").c_str()))throw runtime_error("checkpoint write failed");
    }
    cout<<"total_s="<<elapsed()<<endl;
}
