package personal.dragonaudio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;
import java.util.stream.Stream;
import javax.sound.sampled.*;
import com.google.gson.reflect.TypeToken;

final class Library {
    record Clip(String source,String cue,String title,String album,Path pcm,int channels,long frames,int weight) {
        double seconds(){return frames/44100.0;}
        boolean music(){return cue.startsWith("music.");}
    }
    static final class Edit {
        String cue="", title="", album="";
        double start, end, fadeIn, fadeOut, loopBlend;
        boolean normalize, trimSilence;
        int weight=1;
    }
    record Index(List<Clip> clips,Map<String,List<Clip>> cues,List<String> issues) {
        static Index empty(){return new Index(List.of(),Map.of(),List.of());}
        Clip pick(String cue,Random rng) {
            List<Clip> list=cues.get(cue); if(list==null||list.isEmpty()) return null;
            int total=0;for(Clip c:list)total+=c.weight();
            int offset=rng.nextInt(total);
            for(Clip c:list){
                offset-=c.weight();
                if(offset<0){
                    if(playable(c))return c;
                    return list.stream().filter(Index::playable).findFirst().orElse(null);
                }
            }
            return null;
        }
        private static boolean playable(Clip c){return Files.isRegularFile(c.pcm())&&Files.isReadable(c.pcm());}
    }
    static final List<String> CONTEXTS=List.of("exploration","flight","first_flight","high_altitude","fast_flight","bonding","sanctuary","conversation","combat","danger","relaxing","emotional_reunion");
    static final Map<String,String> TITLES=Map.of("for the dancing and the dreaming","emotional_reunion","stoick finds beauty","emotional_reunion","test drive","first_flight","romantic flight","flight","forbidden friendship","bonding","where no one goes","fast_flight","flying with mother","high_altitude","dragon racing","fast_flight","valka s dragon sanctuary","sanctuary");
    final Path root,assets,cache,config;
    Library(Path root){this.root=root;assets=root.resolve("assets");cache=root.resolve("cache");config=root.resolve("config");}
    void layout() throws IOException {
        for(Path p:List.of(assets,cache,config,root.resolve("tools")))Files.createDirectories(p);
        for(String k:CONTEXTS)Files.createDirectories(assets.resolve("music").resolve(k));
        for(String k:List.of("inbox","environments","effects","wingbeats"))Files.createDirectories(assets.resolve(k));
        for(var p:Profiles.BY_ID.values()) for(String k:List.of("flight","vocalizations","attacks","abilities","conversation"))Files.createDirectories(assets.resolve("dragons").resolve(p.folder()).resolve(k));
    }
    Map<String,Edit> edits() throws IOException {
        Path path=config.resolve("mappings.json"); if(!Files.exists(path))return new TreeMap<>();
        try(var r=Files.newBufferedReader(path)){
            Map<String,Edit> data=Settings.JSON.fromJson(r,new TypeToken<TreeMap<String,Edit>>(){}.getType());
            if(data==null)throw new IOException("Empty mappings.json");return data;
        }
    }
    void edit(String source,Edit edit)throws IOException{
        var all=edits();all.put(source,edit);Settings.atomic(config.resolve("mappings.json"),Settings.JSON.toJson(all));
    }
    static String norm(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+"," ").trim();}
    static String suggest(String source,String title){
        String[] parts=source.toLowerCase(Locale.ROOT).split("/");
        if(!parts[0].equals("dragons")){
            String name=norm(title);
            for(var e:TITLES.entrySet())if((" "+name+" ").contains(" "+e.getKey()+" "))return "music."+e.getValue();
        }
        if(parts.length>=3&&parts[0].equals("music"))return "music."+parts[1];
        int start=parts[0].equals("dragons")?1:0;
        boolean attackStageFile=start==1&&parts.length==5&&parts[2].equals("attacks");
        if(!attackStageFile&&parts.length-start>=(start==1?4:3)&&!parts[0].equals("inbox"))return canonicalCue(String.join(".",Arrays.copyOfRange(parts,start,parts.length-1)));
        if(parts.length>=2&&!parts[0].equals("inbox")){
            String stem=parts[parts.length-1].replaceFirst("\\.[^.]+$","").replaceFirst("[-_ ]?[0-9]+$","").replaceAll("[^a-z0-9_]+","_");
            return canonicalCue(String.join(".",Arrays.copyOfRange(parts,start,parts.length-1))+"."+stem);
        }
        return "unassigned";
    }
    static String canonicalCue(String cue){
        if(cue.endsWith(".flight.dive_loop"))return cue.substring(0,cue.lastIndexOf('.')+1)+"whistle";
        if(cue.endsWith(".flight.dive_end"))return cue.substring(0,cue.lastIndexOf('.')+1)+"pullout";
        return cue;
    }
    static boolean supported(Path p){return p.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(wav|ogg|mp3)");}
    static String hash(Path p)throws Exception{
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=Files.newInputStream(p)){byte[] buf=new byte[65536];for(int n;(n=in.read(buf))!=-1;)d.update(buf,0,n);}
        return HexFormat.of().formatHex(d.digest());
    }
    void importFile(Path input)throws Exception{
        if(!Files.isRegularFile(input)||!supported(input))throw new IOException("Choose a WAV, OGG or MP3");
        if(input.toAbsolutePath().normalize().startsWith(assets.toAbsolutePath().normalize()))return;
        Path inbox=assets.resolve("inbox");Files.createDirectories(inbox);
        String digest=hash(input);
        try(Stream<Path> paths=Files.walk(assets)){for(Path p:paths.filter(Library::supported).toList())if(Files.size(p)==Files.size(input)&&digest.equals(hash(p)))return;}
        Path dest=inbox.resolve(input.getFileName());if(Files.exists(dest))dest=inbox.resolve(digest.substring(0,12)+"-"+input.getFileName());
        Path tmp=Files.createTempFile(inbox,"copy-",".tmp");
        try{Files.copy(input,tmp,StandardCopyOption.REPLACE_EXISTING);Files.move(tmp,dest);}finally{Files.deleteIfExists(tmp);}
    }
    void importFiles(List<Path> files,List<String> issues){
        for(Path file:files){
            try{importFile(file);}
            catch(Exception ex){issues.add(file.getFileName()+" — "+ex.getMessage());}
        }
    }
    Index scan()throws Exception{return scan(List.of());}
    Index scan(List<String> priorIssues)throws Exception{
        layout();List<String> issues=new ArrayList<>(priorIssues);
        Map<String,Edit> edits;
        try{edits=edits();}
        catch(IOException | com.google.gson.JsonParseException ex){
            issues.add("Could not read mappings.json. Using default assignments. Repair or rename the file, then rescan.");
            edits=Map.of();
        }
        List<Clip> clips=new ArrayList<>();
        Map<String,List<Clip>> cues=new HashMap<>();Set<String> needsDecoder=new LinkedHashSet<>();
        var decoder=new Decoder();
        Set<String> paths=new HashSet<>(),seen=new HashSet<>();
        try(Stream<Path> walk=Files.walk(assets)){
            for(Path p:walk.filter(Files::isRegularFile).filter(Library::supported).sorted().toList()){
                String rel=assets.relativize(p).toString().replace('\\','/');paths.add(rel);
                try{
                    String digest=hash(p);var variants=new LinkedHashMap<String,Edit>();
                    variants.put(rel,edits.getOrDefault(rel,new Edit()));
                    edits.forEach((k,v)->{if(k.startsWith(rel+"#"))variants.put(k,v);});
                    for(var variant:variants.entrySet())try{
                        Edit e=variant.getValue();
                        if(e==null)throw new IOException("Empty mapping");
                        String label=p.getFileName().toString().replaceFirst("\\.[^.]+$","");
                        boolean automatic=e.cue==null||e.cue.isBlank();
                        String cue=automatic?suggest(rel,label):canonicalCue(e.cue.trim().toLowerCase(Locale.ROOT));
                        int channels=cue.startsWith("music.")||cue.equals("unassigned")?2:1;
                        String spec=Settings.JSON.toJson(List.of(2,channels,e.start,e.end,e.fadeIn,e.fadeOut,e.loopBlend,e.normalize,e.trimSilence));
                        String id=digest+"-"+UUID.nameUUIDFromBytes(spec.getBytes(StandardCharsets.UTF_8));
                        Path pcm=cache.resolve(id+".pcm");Path tags=cache.resolve(id+".json");
                        long bytes=Files.isRegularFile(pcm)?Files.size(pcm):0;
                        if(bytes==0||bytes%(2L*channels)!=0)prepare(p,pcm,tags,e,channels,decoder);
                        String[] meta=metadata(tags);
                        String title=blank(e.title,blank(meta[0],label));
                        if(automatic&&cue.equals("unassigned"))cue=suggest(rel,title);
                        if(!seen.add(id+"@"+cue))continue;
                        var c=new Clip(variant.getKey(),cue,title,blank(e.album,blank(meta[1],"")),pcm,channels,Files.size(pcm)/(2L*channels),Math.clamp(e.weight,1,100));
                        clips.add(c);cues.computeIfAbsent(cue,k->new ArrayList<>()).add(c);
                    }catch(DecoderUnavailable ex){needsDecoder.add(rel);}
                    catch(Exception ex){issues.add(variant.getKey()+" — "+ex.getMessage());}
                }catch(Exception ex){issues.add(rel+" — "+ex.getMessage());}
            }
        }
        if(!needsDecoder.isEmpty())issues.add("FFmpeg is unavailable. Install it on PATH, place it in tools, or set DCA_FFMPEG. Then rescan. Affected recordings ("+needsDecoder.size()+"): "+String.join(", ",needsDecoder));
        for(String key:edits.keySet())if(!paths.contains(key.split("#",2)[0]))issues.add("Missing file: "+key);
        return new Index(List.copyOf(clips),Map.copyOf(cues),List.copyOf(issues));
    }
    private static String blank(String value,String fallback){return value==null||value.isBlank()?fallback:value;}
    private static String[] metadata(Path path){
        try{
            String[] data=Settings.JSON.fromJson(Files.readString(path),String[].class);
            if(data!=null&&data.length>=2)return data;
        }catch(IOException | com.google.gson.JsonParseException ignored){}
        return new String[]{"",""};
    }
    private static final class Decoder { boolean unavailable; }
    private static final class DecoderUnavailable extends IOException {}

    private boolean copyWav(Path source, Path target,int channels,Edit edit)throws IOException {
        if(!source.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".wav")
                || edit.start!=0 || edit.end!=0 || edit.fadeIn!=0 || edit.fadeOut!=0 || edit.loopBlend!=0
                || edit.normalize || edit.trimSilence) return false;
        try(var original=AudioSystem.getAudioInputStream(source.toFile())){
            var format=new AudioFormat(44100,16,channels,true,false);
            try(var converted=AudioSystem.getAudioInputStream(format,original)){
                Files.copy(converted,target,StandardCopyOption.REPLACE_EXISTING);
                if(Files.size(target)<channels*2)throw new IOException("WAV contains no audio");
                return true;
            }
        }catch(UnsupportedAudioFileException | IllegalArgumentException unsupported){return false;}
    }

    private void prepare(Path source,Path target,Path tags,Edit e,int channels,Decoder decoder)throws Exception{
        if(!Double.isFinite(e.start+e.end+e.fadeIn+e.fadeOut+e.loopBlend)||e.start<0||e.end<0||(e.end>0&&e.end<=e.start)||Math.min(e.fadeIn,Math.min(e.fadeOut,e.loopBlend))<0)throw new IOException("Invalid edit times");
        Path tmp=Files.createTempFile(cache,"audio-",".tmp"),log=Files.createTempFile(cache,"convert-",".log");
        try{
            if(copyWav(source,tmp,channels,e)){
                Settings.atomic(tags,Settings.JSON.toJson(new String[]{"",""}));
                Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING);
                return;
            }
            if(decoder.unavailable)throw new DecoderUnavailable();
            String ff=System.getenv("DCA_FFMPEG");
            if(ff==null||ff.isBlank()){Path bundled=root.resolve("tools/ffmpeg.exe");ff=Files.isRegularFile(bundled)?bundled.toString():"ffmpeg";}
            List<String> cmd=new ArrayList<>(List.of(ff,"-hide_banner","-nostdin","-y","-nostats","-i",source.toString(),"-vn","-map","0:a:0"));
            List<String> filters=new ArrayList<>();
            if(e.start>0||e.end>0){filters.add("atrim=start="+e.start+(e.end>0?":end="+e.end:""));filters.add("asetpts=PTS-STARTPTS");}
            if(e.trimSilence){String trim="silenceremove=start_periods=1:start_duration=0.04:start_threshold=-50dB";filters.addAll(List.of(trim,"areverse",trim,"areverse"));}
            if(e.normalize)filters.add("loudnorm=I=-18:TP=-2:LRA=11");
            if(e.fadeIn>0)filters.add("afade=t=in:d="+e.fadeIn);
            if(e.fadeOut>0)filters.addAll(List.of("areverse","afade=t=in:d="+e.fadeOut,"areverse"));
            if(!filters.isEmpty())cmd.addAll(List.of("-af",String.join(",",filters)));
            cmd.addAll(List.of("-ar","44100","-ac",Integer.toString(channels),"-f","s16le",tmp.toString()));
            Process proc;
            try{proc=new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(log.toFile()).start();}
            catch(IOException missing){decoder.unavailable=true;throw new DecoderUnavailable();}
            try{if(!proc.waitFor(15,TimeUnit.MINUTES))throw new IOException("Audio conversion timed out");}
            finally{if(proc.isAlive())proc.destroyForcibly();}
            if(proc.exitValue()!=0||Files.size(tmp)<channels*2)throw new IOException("FFmpeg could not decode the selected segment");
            if(e.loopBlend>0)blend(tmp,channels,e.loopBlend);
            String[] metadata={"",""};for(String line:Files.readAllLines(log,StandardCharsets.ISO_8859_1)){
                var m=Pattern.compile("^\\s*(title|album)\\s*:\\s*(.+)$",Pattern.CASE_INSENSITIVE).matcher(line);
                if(m.matches())metadata[m.group(1).equalsIgnoreCase("title")?0:1]=new String(m.group(2).strip().getBytes(StandardCharsets.ISO_8859_1),StandardCharsets.UTF_8);
            }
            Settings.atomic(tags,Settings.JSON.toJson(metadata));Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);Files.deleteIfExists(log);}
    }
    // Rotate the loop boundary into the overlap; the sample after the blend is the original head at N.
    static void blend(Path path,int channels,double seconds)throws IOException{
        try(RandomAccessFile file=new RandomAccessFile(path.toFile(),"rw")){
            long frames=file.length()/(2*channels);int n=(int)Math.min(Math.min(frames/3,44100*4),seconds*44100);
            if(n<2)return;
            int bytes=n*channels*2;byte[] head=new byte[bytes],tail=new byte[bytes];
            file.readFully(head);file.seek(file.length()-bytes);file.readFully(tail);
            var a=java.nio.ByteBuffer.wrap(head).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            var b=java.nio.ByteBuffer.wrap(tail).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            for(int i=0;i<a.capacity();i++){double t=(double)(i/channels)/(n-1);a.put(i,(short)Math.round(b.get(i)*(1-t)+a.get(i)*t));}
            file.seek(0);file.write(head);file.setLength(file.length()-bytes);
        }
    }
}
