package ru.doska;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;
import static org.junit.Assert.*;

public class SubjectNetTest {
    private static final int PREFIX=65537,N=1000,D=8;
    private static final long K=(0x890aL<<47)|12;
    private static ByteBuffer fixture(int bits) {
        int row=4+D*bits/8;
        ByteBuffer b=ByteBuffer.allocate(64+PREFIX*4+12*N+(1+20)*D*4+N*row).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x314b5344).putInt(1).putInt(bits).putInt(N).putInt(D).putInt(20).putInt(1).putInt(row).putInt(16);
        b.position(64);
        for(int i=0;i<PREFIX;i++)b.putInt(i<=(K>>>47)?0:N);
        for(int i=0;i<N;i++)b.putLong(K+i);
        for(int i=0;i<N;i++)b.putFloat(1);
        for(int i=0;i<D;i++)b.putFloat(0);
        // Two signed coordinates and class 3 make byte-order and sign errors observable.
        for(int i=0;i<20;i++)for(int j=0;j<D;j++)b.putFloat(i==3?(j==0?1:j==1?-1:0):0);
        for(int i=0;i<N;i++){
            b.putFloat(.5f);
            if(bits==4)b.put((byte)0x4a);else b.put((byte)130).put((byte)124);
            for(int j=2;j<D;j+=8/bits)b.put(bits==4?(byte)0x88:(byte)0x80);
        }
        b.flip();
        return b;
    }
    @Test public void signedCodes()throws Exception{
        for(int bits:new int[]{4,8}){
            SubjectNet net=new SubjectNet(fixture(bits));
            for(long key:new long[]{K,K+437,K+N-1}){
                SubjectNet.Result r=net.predictKeys(new long[]{key});
                assertEquals(1,r.matched);
                assertEquals(3,r.best);
                assertEquals(1/Math.sqrt(2)+2/Math.sqrt(5),r.logits[3],1e-5);
            }
            assertEquals(0,net.predictKeys(new long[]{K-1,K+N,Long.MAX_VALUE}).matched);
            assertEquals((N+21)*D,net.parameters());
        }
    }
    @Test public void truncated() {
        ByteBuffer v=fixture(4);v.limit(v.capacity()-1);
        assertThrows(IOException.class,()->new SubjectNet(v));
    }
    @Test public void corruptedIndex(){
        ByteBuffer v=fixture(4);v.putInt(64+100*4,N+1);
        assertThrows(IOException.class,()->new SubjectNet(v));
    }
    @Test public void slicedBuffer()throws Exception{
        ByteBuffer f=fixture(4);
        ByteBuffer v=ByteBuffer.allocate(f.limit()+64);v.position(64);v.put(f);v.position(64);
        assertEquals(3,new SubjectNet(v).predictKeys(new long[]{K}).best);
    }
}
