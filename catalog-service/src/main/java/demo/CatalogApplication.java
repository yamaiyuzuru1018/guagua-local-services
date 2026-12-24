package demo;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import com.netflix.loadbalancer.BaseLoadBalancer;
import com.netflix.loadbalancer.RoundRobinRule;
import com.netflix.loadbalancer.Server;
import feign.*;
import feign.jackson.*;

@SpringBootApplication @RestController
public class CatalogApplication {
 private final JdbcTemplate db;
 private final DiscoveryClient discovery;
 private final BaseLoadBalancer ribbon=new BaseLoadBalancer();
 public CatalogApplication(JdbcTemplate db,DiscoveryClient discovery){this.db=db;this.discovery=discovery;ribbon.setRule(new RoundRobinRule());}
 public static void main(String[] args){SpringApplication.run(CatalogApplication.class,args);}
 private ResponseStatusException bad(String s){return new ResponseStatusException(HttpStatus.BAD_REQUEST,s);}
 @GetMapping("/api/categories") public List<Map<String,Object>> categories(){return db.queryForList("SELECT * FROM categories ORDER BY id");}
 @PostMapping("/api/categories") public Map<String,Object> category(@RequestBody Map<String,String>b){db.update("INSERT INTO categories(name) VALUES(?)",b.get("name"));return Map.of("ok",true);}
 @GetMapping("/api/listings") public List<Map<String,Object>> listings(@RequestParam(required=false)String city,@RequestParam(required=false)String q){return db.queryForList("SELECT l.*,c.name category_name FROM listings l JOIN categories c ON c.id=l.category_id WHERE (? IS NULL OR l.city=?) AND (? IS NULL OR l.title LIKE ?) ORDER BY l.id DESC",city,city,q,q==null?null:"%"+q+"%");}
 @GetMapping("/internal/listings/{id}") public Map<String,Object> listing(@PathVariable long id){return db.queryForMap("SELECT * FROM listings WHERE id=?",id);}
 @PostMapping("/api/listings") public Map<String,Object> publish(@RequestBody Map<String,Object>b){if(new BigDecimal(b.get("price").toString()).signum()<0||Integer.parseInt(b.get("stock").toString())<1)throw bad("价格或库存无效");Map<String,Object>d=new LinkedHashMap<>();for(String k:List.of("category_id","title","city","address","seller","price","stock","description"))d.put(k,b.get(k));d.put("status","上架");long id=new SimpleJdbcInsert(db).withTableName("listings").usingGeneratedKeyColumns("id").executeAndReturnKey(d).longValue();return Map.of("id",id);}
 @PostMapping("/api/favorites/{id}") public Map<String,Object> favorite(@PathVariable long id,@RequestBody Map<String,String>b){String reader=b.get("reader");if(reader==null||reader.isBlank())throw bad("请输入昵称");int n=db.update("DELETE FROM favorites WHERE listing_id=? AND reader=?",id,reader);if(n==0)db.update("INSERT INTO favorites(listing_id,reader) VALUES(?,?)",id,reader);return Map.of("favorite",n==0);}
 @GetMapping("/api/favorites") public List<Map<String,Object>> favorites(@RequestParam String reader){return db.queryForList("SELECT l.*,c.name category_name FROM favorites f JOIN listings l ON l.id=f.listing_id JOIN categories c ON c.id=l.category_id WHERE f.reader=? ORDER BY f.id DESC",reader);}
 @GetMapping("/api/reviews/{id}") public List<Map<String,Object>> reviews(@PathVariable long id){return db.queryForList("SELECT * FROM reviews WHERE listing_id=? ORDER BY id DESC",id);}
 @PostMapping("/api/reviews/{id}") public Map<String,Object> review(@PathVariable long id,@RequestBody Map<String,Object>b){int rating=Integer.parseInt(b.get("rating").toString());if(rating<1||rating>5)throw bad("评分应为1至5");db.update("INSERT INTO reviews(listing_id,author,rating,content) VALUES(?,?,?,?)",id,b.get("author"),rating,b.get("content"));return Map.of("ok",true);}
 @PostMapping("/internal/reserve") @Transactional public Map<String,Object> reserve(@RequestBody Map<String,Object>b){String no=b.get("order_no").toString();long id=Long.parseLong(b.get("listing_id").toString());int qty=Integer.parseInt(b.get("quantity").toString());if(qty<1)throw bad("数量无效");Integer existing=db.queryForObject("SELECT COUNT(*) FROM reservations WHERE order_no=?",Integer.class,no);if(existing!=null&&existing>0)return Map.of("reserved",true);if(db.update("UPDATE listings SET stock=stock-? WHERE id=? AND stock>=? AND status='上架'",qty,id,qty)!=1)throw bad("库存不足或商品下架");db.update("INSERT INTO reservations(order_no,listing_id,quantity) VALUES(?,?,?)",no,id,qty);return Map.of("reserved",true);}
 // Ribbon chooses a Nacos-discovered order instance before the Feign request.
 private OrderWire orderClient(){List<ServiceInstance> instances=discovery.getInstances("guagua-order");if(instances.isEmpty())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"订单服务未注册");Server server; synchronized(ribbon){ribbon.setServersList(instances.stream().map(i->new Server(i.getHost(),i.getPort())).toList());server=ribbon.chooseServer(null);}if(server==null)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"没有可用订单实例");return Feign.builder().encoder(new JacksonEncoder()).decoder(new JacksonDecoder()).target(OrderWire.class,"http://"+server.getHostPort());}
 interface OrderWire {
  @RequestLine("POST /internal/orders") @Headers("Content-Type: application/json") Map<String,Object> create(Map<String,Object> body);
  @RequestLine("GET /internal/orders?buyer={buyer}") List<Map<String,Object>> list(@Param("buyer")String buyer);
  @RequestLine("POST /internal/orders/{no}/retry") Map<String,Object> retry(@Param("no")String no);
 }
 @PostMapping("/api/orders")public Map<String,Object> order(@RequestBody Map<String,Object>b){return orderClient().create(b);}
 @GetMapping("/api/orders")public List<Map<String,Object>> orders(@RequestParam String buyer){return orderClient().list(buyer);}
 @PostMapping("/api/orders/{no}/retry")public Map<String,Object> retry(@PathVariable String no){return orderClient().retry(no);}
}
