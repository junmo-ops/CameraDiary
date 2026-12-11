package local.cameradiary;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Applies a display transform to a locally recorded MP4 without re-encoding. */
final class VideoMirror {
    private static final int MOOV=0x6d6f6f76, TRAK=0x7472616b, TKHD=0x746b6864;
    private static final int MDIA=0x6d646961, HDLR=0x68646c72, VIDE=0x76696465;

    private VideoMirror() {}

    static void apply(File file) throws IOException {
        try (RandomAccessFile mp4=new RandomAccessFile(file,"rw")) {
            Box moov=find(mp4,0,mp4.length(),MOOV);
            if(moov==null)throw new IOException("No movie");
            for(long p=moov.start;p<moov.end;){
                Box track=readBox(mp4,p,moov.end);
                p=track.end;
                if(track.type!=TRAK)continue;
                Box media=find(mp4,track.start,track.end,MDIA);
                Box handler=media==null?null:find(mp4,media.start,media.end,HDLR);
                if(handler==null || handler.end-handler.start<12)continue;
                mp4.seek(handler.start+8);
                if(mp4.readInt()!=VIDE)continue;
                Box header=find(mp4,track.start,track.end,TKHD);
                if(header==null)throw new IOException("No track header");
                reflect(mp4,header);
                return;
            }
            throw new IOException("No video track");
        }
    }

    private static void reflect(RandomAccessFile mp4,Box header) throws IOException {
        mp4.seek(header.start);
        int version=mp4.readUnsignedByte();
        if(version!=0 && version!=1)throw new IOException("Unknown track header");
        long offset=header.start+(version==0?40:52);
        if(header.end-offset<44)throw new IOException("Truncated transform");
        mp4.seek(offset);
        byte[] original=new byte[36];
        mp4.readFully(original);
        java.nio.ByteBuffer matrix=java.nio.ByteBuffer.wrap(original.clone());
        int a=matrix.getInt(0), c=matrix.getInt(12), x=matrix.getInt(24);
        int width=mp4.readInt(), height=mp4.readInt();
        if(width<=0 || height<=0 || matrix.getInt(8)!=0 || matrix.getInt(20)!=0 ||
            matrix.getInt(32)!=(1<<30) || Math.abs((long)a)+Math.abs((long)c)!=65536)
            throw new IOException("Unsupported display transform");
        // Reflect the displayed x coordinate about the existing bounding box center.
        long translated=(long)x+(((long)a*width+(long)c*height)>>16);
        if(translated<Integer.MIN_VALUE || translated>Integer.MAX_VALUE)
            throw new IOException("Transform out of range");
        matrix.putInt(0,-a).putInt(12,-c).putInt(24,(int)translated);
        mp4.seek(offset);
        try {
            mp4.write(matrix.array());
        } catch(IOException failure) {
            mp4.seek(offset);
            mp4.write(original);
            throw failure;
        }
    }

    private static Box find(RandomAccessFile mp4,long start,long end,int type) throws IOException {
        for(long p=start;p<end;){
            Box box=readBox(mp4,p,end);
            if(box.type==type)return box;
            p=box.end;
        }
        return null;
    }

    private static Box readBox(RandomAccessFile mp4,long start,long end) throws IOException {
        if(end-start<8)throw new IOException("Truncated box");
        mp4.seek(start);
        long size=Integer.toUnsignedLong(mp4.readInt());
        int type=mp4.readInt();
        int header=8;
        if(size==1){
            if(end-start<16)throw new IOException("Truncated extended box");
            size=mp4.readLong();
            header=16;
        }else if(size==0)size=end-start;
        if(size<header || size>end-start)throw new IOException("Invalid box size");
        return new Box(type,start+header,start+size);
    }

    private static final class Box {
        final int type;
        final long start,end;
        Box(int type,long start,long end){this.type=type;this.start=start;this.end=end;}
    }
}
