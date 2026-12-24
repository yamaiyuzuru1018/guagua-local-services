package demo;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication @EnableFeignClients @RestController
public class OrderApplication {
 private final JdbcTemplate db;
 private final StringRedisTemplate redis;
 private final CatalogClient catalog;
 public OrderApplication(JdbcTemplate db,StringRedisTemplate redis,CatalogClient catalog){this.db=db;this.redis=redis;this.catalog=catalog;}
 public static void main(String[] args){SpringApplication.run(OrderApplication.class,args);}
 @FeignClient(name="guagua-catalog") interface CatalogClient {
  @GetMapping("/internal/listings/{id}") Map<String,Object> listing(@PathVariable("id")long id);
  @PostMapping("/internal/reserve") Map<String,Object> reserve(@RequestBody Map<String,Object> b);
 }
 @PostMapping("/internal/orders") public Map<String,Object> create(@RequestBody Map<String,Object>b){long id=Long.parseLong(b.get("listing_id").toString());int qty=Integer.parseInt(b.get("quantity").toString());String buyer=Objects.toString(b.get("buyer"),"").trim();if(qty<1||buyer.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"请填写购买人和数量");String key="guagua:order:"+id+":"+buyer,token=UUID.randomUUID().toString();Boolean locked=redis.opsForValue().setIfAbsent(key,token,Duration.ofSeconds(15));if(!Boolean.TRUE.equals(locked))throw new ResponseStatusException(HttpStatus.CONFLICT,"订单正在处理");try{
  Map<String,Object> listing=catalog.listing(id);BigDecimal price=new BigDecimal(listing.get("price").toString()),total=price.multiply(BigDecimal.valueOf(qty));String no="GG"+UUID.randomUUID().toString().replace("-","");new SimpleJdbcInsert(db).withTableName("orders").usingGeneratedKeyColumns("id").executeAndReturnKey(Map.of("order_no",no,"listing_id",id,"buyer",buyer,"quantity",qty,"unit_price",price,"total",total,"status","待确认"));confirm(no);return db.queryForMap("SELECT * FROM orders WHERE order_no=?",no);
 }finally{try{redis.execute(new DefaultRedisScript<>("if redis.call('get',KEYS[1])==ARGV[1] then return redis.call('del',KEYS[1]) else return 0 end",Long.class),List.of(key),token);}catch(Exception ignored){}}}
 private void confirm(String no){Map<String,Object>o=db.queryForMap("SELECT * FROM orders WHERE order_no=?",no);if(!"待确认".equals(o.get("status")))return;try{catalog.reserve(Map.of("order_no",no,"listing_id",o.get("listing_id"),"quantity",o.get("quantity")));db.update("UPDATE orders SET status='已确认' WHERE order_no=?",no);}catch(feign.FeignException.BadRequest e){db.update("UPDATE orders SET status='已失败' WHERE order_no=?",no);}catch(Exception e){/* Keep pending for an idempotent retry after service recovery. */}}
 @PostMapping("/internal/orders/{no}/retry")public Map<String,Object> retry(@PathVariable String no){confirm(no);return db.queryForMap("SELECT * FROM orders WHERE order_no=?",no);}
 @GetMapping("/internal/orders")public List<Map<String,Object>> orders(@RequestParam String buyer){return db.queryForList("SELECT * FROM orders WHERE buyer=? ORDER BY id DESC",buyer);}
}
