package kz.darihana;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

public final class DarihanaApplication {
 static class State implements Serializable { private static final long serialVersionUID=1; String user,salt,hash; boolean catalogInitialized; List<Map<String,String>> medicines=new ArrayList<>(),sales=new ArrayList<>(),expenses=new ArrayList<>(),purchases=new ArrayList<>(); }
 static State state; static Path file; static final SecureRandom random=new SecureRandom();
 static final Map<String,Long> sessions=new ConcurrentHashMap<>(); static final Map<String,long[]> attempts=new HashMap<>();
 public static void main(String[] args)throws Exception {
  String dir=System.getenv().getOrDefault("DATA_DIR",System.getProperty("data.dir","data")); file=Paths.get(dir,"darihana.bin"); Files.createDirectories(file.toAbsolutePath().getParent());
  if(Files.exists(file))try(ObjectInputStream in=new ObjectInputStream(Files.newInputStream(file))){state=(State)in.readObject();}else {state=new State(); Path old=Paths.get(dir,"medicines.tsv"); if(Files.exists(old))for(String line:Files.readAllLines(old)){String[] p=line.split("\t"); if(p.length==5){Map<String,String> m=new LinkedHashMap<>(); m.put("id",UUID.randomUUID().toString());m.put("name",decode(p[0]));m.put("category",decode(p[1]));m.put("maker",decode(p[2]));m.put("price",p[3]);m.put("stock",p[4]);m.put("cost","0");state.medicines.add(m);}} save();}
  if(!state.catalogInitialized){seedCatalog();state.catalogInitialized=true;save();}
  int port=Integer.parseInt(System.getenv().getOrDefault("PORT",System.getProperty("port","8080"))); HttpServer server=HttpServer.create(new InetSocketAddress("0.0.0.0",port),0);server.createContext("/api/",DarihanaApplication::api);server.createContext("/",DarihanaApplication::asset);server.setExecutor(Executors.newFixedThreadPool(8));server.start();System.out.println("Darihana: http://localhost:"+port);
  if(Arrays.asList(args).contains("--open"))try{if(System.getProperty("os.name").toLowerCase().contains("win"))new ProcessBuilder("rundll32","url.dll,FileProtocolHandler","http://localhost:"+port).start();}catch(Exception ignored){}
 }
 static void seedCatalog(){
  String[][] rows={
   {"paracetamol","Парацетамол 500 мг","Таблеткалар","450","700","tablets.png"},
   {"ibuprofen","Ибупрофен 200 мг","Таблеткалар","800","1200","tablets.png"},
   {"loratadine","Лоратадин 10 мг","Таблеткалар","600","950","tablets.png"},
   {"vitamin-c","С дәрумені","Дәрумендер","1100","1700","product-generic.png"},
   {"vitamin-d3","D3 дәрумені","Дәрумендер","2200","3200","product-generic.png"},
   {"magnesium","Магний B6","Дәрумендер","1900","2800","product-generic.png"},
   {"ambroxol","Амброксол шәрбаты","Шәрбаттар","900","1400","syrup.png"},
   {"lactulose","Лактулоза шәрбаты","Шәрбаттар","1700","2500","syrup.png"},
   {"saline","Мұрынға арналған тұзды ерітінді","Ерітінділер","700","1100","drops.png"}
  };
  for(String[] r:rows){boolean exists=state.medicines.stream().anyMatch(m->m.get("id").equals("catalog-"+r[0])||m.get("name").equalsIgnoreCase(r[1]));if(exists)continue;Map<String,String> m=new LinkedHashMap<>();m.put("id","catalog-"+r[0]);m.put("name",r[1]);m.put("category",r[2]);m.put("maker","Өндірушіні көрсетіңіз");m.put("cost",r[3]);m.put("price",r[4]);m.put("stock","0");m.put("image","/assets/"+r[5]);m.put("sample","true");state.medicines.add(m);}
 }
 static String decode(String s){return new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8);}
 static void save()throws Exception {Path tmp=file.resolveSibling("darihana.tmp");try(ObjectOutputStream out=new ObjectOutputStream(Files.newOutputStream(tmp))){out.writeObject(state);}try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}}
 static String token(){byte[] b=new byte[32];random.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
 static String hash(String password,String salt)throws Exception{return Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(password.toCharArray(),Base64.getUrlDecoder().decode(salt),210000,256)).getEncoded());}
 static String sid(HttpExchange x){for(String c:x.getRequestHeaders().getOrDefault("Cookie",List.of()))for(String p:c.split(";"))if(p.trim().startsWith("sid="))return p.trim().substring(4);return "";}
 static boolean authenticated(HttpExchange x){Long expiry=sessions.get(sid(x));return expiry!=null&&expiry>System.currentTimeMillis();}
 static void cookie(HttpExchange x,String value){x.getResponseHeaders().add("Set-Cookie","sid="+value+"; Path=/; HttpOnly; SameSite=Strict; Max-Age="+(value.isEmpty()?"0":"43200")+("https".equalsIgnoreCase(x.getRequestHeaders().getFirst("X-Forwarded-Proto"))?"; Secure":""));}
 static synchronized void api(HttpExchange x)throws IOException {
  State before=null;
  try {
   String route=x.getRequestURI().getPath().substring(5),method=x.getRequestMethod();boolean post=method.equals("POST");
   if(!post&&!method.equals("GET")){send(x,405,Map.of("error","Бұл әдіс қолдау таппайды"));return;}
   if(post&&!"1".equals(x.getRequestHeaders().getFirst("X-Darihana"))){send(x,403,Map.of("error","Бетті жаңартыңыз"));return;}
   Map<String,String> f=new HashMap<>(); if(post){byte[] b=x.getRequestBody().readNBytes(1100001);if(b.length>1100000)throw new IllegalArgumentException("Сұрау көлемі тым үлкен");for(String pair:new String(b,StandardCharsets.UTF_8).split("&")){String[] p=pair.split("=",2);f.put(URLDecoder.decode(p[0],"UTF-8"),p.length==2?URLDecoder.decode(p[1],"UTF-8"):"");}}
   if(route.equals("session")&&!post){send(x,200,Map.of("setup",state.user==null,"authenticated",authenticated(x),"user",authenticated(x)?state.user:""));return;}
   if((route.equals("setup")||route.equals("login"))&&post){
    String ip=x.getRemoteAddress().getAddress().getHostAddress();long[] a=attempts.computeIfAbsent(ip,k->new long[]{0,System.currentTimeMillis()});if(System.currentTimeMillis()-a[1]>300000){a[0]=0;a[1]=System.currentTimeMillis();}if(a[0]>=10){send(x,429,Map.of("error","Келесі әрекетке дейін 5 минут күтіңіз"));return;}
    String u=req(f,"user"),p=req(f,"password");
    if(route.equals("setup")){if(state.user!=null)throw new IllegalArgumentException("Әкімші тіркелгісі бұрын жасалған");if(p.length()<8)throw new IllegalArgumentException("Құпиясөз кемінде 8 таңбадан тұруы керек");before=copy();state.user=u;state.salt=token();state.hash=hash(p,state.salt);save();}
    else if(state.user==null||!state.user.equals(u)||!MessageDigest.isEqual(state.hash.getBytes(StandardCharsets.UTF_8),hash(p,state.salt).getBytes(StandardCharsets.UTF_8))){a[0]++;send(x,401,Map.of("error","Логин немесе құпиясөз қате"));return;}
    a[0]=0;sessions.entrySet().removeIf(e->e.getValue()<System.currentTimeMillis());String t=token();sessions.put(t,System.currentTimeMillis()+43200000);cookie(x,t);send(x,200,Map.of("ok",true));return;
   }
   if(!authenticated(x)){send(x,401,Map.of("error","Тіркелгіге кіріңіз"));return;}
   if(route.equals("logout")&&post){sessions.remove(sid(x));cookie(x,"");send(x,200,Map.of("ok",true));return;}
   if(route.equals("data")&&!post){send(x,200,Map.of("medicines",state.medicines,"sales",state.sales,"expenses",state.expenses,"purchases",state.purchases));return;}
   if(!post){send(x,404,Map.of("error","Табылмады"));return;}
   before=copy();
   switch(route){
    case "medicine": {Map<String,String> m=new LinkedHashMap<>();String id=f.getOrDefault("id","");if(!id.isEmpty())m=find(id);else {m.put("id",UUID.randomUUID().toString());m.put("stock",String.valueOf(integer(f,"stock",0)));state.medicines.add(m);}if(f.containsKey("image"))m.put("image",validateImage(f.get("image")));m.put("name",req(f,"name"));m.put("category",req(f,"category"));m.put("maker",req(f,"maker"));m.put("price",String.valueOf(money(f,"price",1)));m.put("cost",String.valueOf(money(f,"cost",0)));break;}
    case "sale": {Map<String,String> m=find(req(f,"id"));int qty=integer(f,"qty",1),stock=Integer.parseInt(m.get("stock"));if(qty>stock)throw new IllegalArgumentException("Қоймада тауар жеткіліксіз");long price=Long.parseLong(m.get("price")),cost=Long.parseLong(m.get("cost"));if(cost==0)throw new IllegalArgumentException("Сату алдында сатып алу бағасын көрсетіңіз");Map<String,String> row=event(f);row.put("name",m.get("name"));row.put("qty",""+qty);row.put("revenue",""+Math.multiplyExact(price,qty));row.put("cost",""+Math.multiplyExact(cost,qty));state.sales.add(row);m.put("stock",""+(stock-qty));break;}
    case "purchase": {Map<String,String> m=find(req(f,"id"));int qty=integer(f,"qty",1),stock=Integer.parseInt(m.get("stock"));long cost=money(f,"cost",1);Map<String,String> row=event(f);row.put("name",m.get("name"));row.put("qty",""+qty);row.put("amount",""+Math.multiplyExact(cost,qty));state.purchases.add(row);m.put("cost",""+Math.round((Double.parseDouble(m.get("cost"))*stock+cost*qty)/(stock+qty)));m.put("stock",""+Math.addExact(stock,qty));break;}
    case "expense": {Map<String,String> row=event(f);row.put("name",req(f,"name"));row.put("category",req(f,"category"));row.put("amount",""+money(f,"amount",1));state.expenses.add(row);break;}
    case "password": {if(!MessageDigest.isEqual(state.hash.getBytes(StandardCharsets.UTF_8),hash(req(f,"old"),state.salt).getBytes(StandardCharsets.UTF_8)))throw new IllegalArgumentException("Ағымдағы құпиясөз қате");String p=req(f,"password");if(p.length()<8)throw new IllegalArgumentException("Кемінде 8 таңба");state.salt=token();state.hash=hash(p,state.salt);sessions.clear();cookie(x,"");break;}
    default:send(x,404,Map.of("error","Табылмады"));return;
   }
   save();send(x,200,Map.of("ok",true));
  }catch(IllegalArgumentException|ArithmeticException e){if(before!=null)state=before;send(x,400,Map.of("error",e.getMessage()==null?"Деректерді тексеріңіз":e.getMessage()));}catch(Exception e){if(before!=null)state=before;e.printStackTrace();send(x,500,Map.of("error","Деректер сақталмады. data бумасына қолжетімділікті тексеріңіз."));}
 }
 static State copy()throws Exception{ByteArrayOutputStream b=new ByteArrayOutputStream();try(ObjectOutputStream o=new ObjectOutputStream(b)){o.writeObject(state);}try(ObjectInputStream i=new ObjectInputStream(new ByteArrayInputStream(b.toByteArray()))){return (State)i.readObject();}}
 static String validateImage(String value) {
  if(value.isEmpty())return "";
  if(List.of("/assets/tablets.png","/assets/syrup.png","/assets/drops.png","/assets/product-generic.png").contains(value))return value;
  if(value.length()>450000||!(value.startsWith("data:image/jpeg;base64,")||value.startsWith("data:image/png;base64,")))throw new IllegalArgumentException("Фото: сығылғаннан кейін 330 КБ-қа дейінгі JPEG/PNG");
  try {byte[] bytes=Base64.getDecoder().decode(value.substring(value.indexOf(',')+1));try(javax.imageio.stream.ImageInputStream in=javax.imageio.ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))){Iterator<javax.imageio.ImageReader> readers=javax.imageio.ImageIO.getImageReaders(in);if(!readers.hasNext())throw new Exception();javax.imageio.ImageReader reader=readers.next();try{reader.setInput(in);String format=reader.getFormatName();if(!(format.equalsIgnoreCase("JPEG")||format.equalsIgnoreCase("PNG"))||(long)reader.getWidth(0)*reader.getHeight(0)>4000000)throw new Exception();}finally{reader.dispose();}}return value;}catch(Exception e){throw new IllegalArgumentException("Фото ашылмады. JPEG немесе PNG таңдаңыз.");}
 }
 static Map<String,String> event(Map<String,String> f){String date=req(f,"date");try{if(LocalDate.parse(date).isAfter(LocalDate.now(ZoneId.of("Asia/Almaty"))))throw new Exception();}catch(Exception e){throw new IllegalArgumentException("Бүгінгі күннен кеш емес күнді көрсетіңіз");}Map<String,String> r=new LinkedHashMap<>();r.put("id",UUID.randomUUID().toString());r.put("date",date);return r;}
 static Map<String,String> find(String id){return state.medicines.stream().filter(m->m.get("id").equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Дәрі табылмады"));}
 static String req(Map<String,String> f,String k){String v=f.getOrDefault(k,"").trim();if(v.isEmpty()||v.length()>200)throw new IllegalArgumentException("Өрістерді толтырыңыз (200 таңбаға дейін)");return v;}
 static long money(Map<String,String> f,String k,int min){try{long n=Long.parseLong(req(f,k));if(n<min||n>1000000000)throw new Exception();return n;}catch(Exception e){throw new IllegalArgumentException("Сома бүтін сан болуы керек: "+min+" бастап 1 000 000 000 ₸ дейін");}}
 static int integer(Map<String,String> f,String k,int min){long n=money(f,k,min);if(n>1000000)throw new IllegalArgumentException("Саны 1 000 000-нан аспауы керек");return (int)n;}
 static String json(Object v){if(v==null)return "null";if(v instanceof Boolean||v instanceof Number)return v.toString();if(v instanceof Map){List<String> p=new ArrayList<>();((Map<?,?>)v).forEach((k,val)->p.add(json(k.toString())+":"+json(val)));return "{"+String.join(",",p)+"}";}if(v instanceof List){List<String> p=new ArrayList<>();for(Object i:(List<?>)v)p.add(json(i));return "["+String.join(",",p)+"]";}StringBuilder b=new StringBuilder("\"");for(char c:v.toString().toCharArray()){if(c=='"'||c=='\\')b.append('\\').append(c);else if(c<32)b.append(String.format("\\u%04x",(int)c));else b.append(c);}return b.append('"').toString();}
 static void send(HttpExchange x,int code,Object value)throws IOException{byte[] b=json(value).getBytes(StandardCharsets.UTF_8);x.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");x.getResponseHeaders().set("Cache-Control","no-store");x.getResponseHeaders().set("X-Content-Type-Options","nosniff");x.sendResponseHeaders(code,b.length);x.getResponseBody().write(b);x.close();}
 static void asset(HttpExchange x)throws IOException{String p=x.getRequestURI().getPath();if(p.equals("/"))p="/index.html";if(p.contains("..")||!x.getRequestMethod().equals("GET")){x.sendResponseHeaders(404,-1);x.close();return;}try(InputStream in=DarihanaApplication.class.getResourceAsStream("/public"+p)){if(in==null){x.sendResponseHeaders(404,-1);return;}byte[] b=in.readAllBytes();x.getResponseHeaders().set("Content-Type",p.endsWith(".html")?"text/html; charset=utf-8":p.endsWith(".js")?"text/javascript; charset=utf-8":p.endsWith(".css")?"text/css; charset=utf-8":"image/png");x.getResponseHeaders().set("X-Frame-Options","DENY");x.getResponseHeaders().set("X-Content-Type-Options","nosniff");x.sendResponseHeaders(200,b.length);x.getResponseBody().write(b);}finally{x.close();}}
}
