package ww;
import com.google.gson.*;
import java.util.*;

public record Choice(String label,String op,String item,String icon,int price) {
    public static List<Choice> rows(JsonObject state,boolean shop){
        List<Choice> result=new ArrayList<>();
        for(var entry:state.getAsJsonObject("catalog").entrySet()){
            String id=entry.getKey(),slot=entry.getValue().getAsJsonArray().get(0).getAsString();
            String name=entry.getValue().getAsJsonArray().get(1).getAsString();
            boolean owned=state.getAsJsonArray("owned").contains(new JsonPrimitive(id));
            boolean worn=state.get(slot).getAsString().equals(id);
            int price=price(state,id);
            if(shop) result.add(new Choice(name+(owned?" · Получено":price==0?" · Бесплатно":" · "+price+" мон."),
                owned?"equip":price==0?"claim":"buy",id,id,price));
            else if(owned) result.add(new Choice(name+(worn?" · Снять":" · Надеть"),worn?"remove":"equip",worn?slot:id,id,0));
        }
        if(!shop) for(String i:List.of("1","2")){
            result.add(new Choice("Сохранить комплект "+i,"save",i,"",0));
            if(state.getAsJsonArray("sets").contains(new JsonPrimitive(i)))result.add(new Choice("Надеть комплект "+i,"load",i,"",0));
        }
        return result;
    }
    public static int price(JsonObject state,String item){
        var prices=state.getAsJsonObject("prices");
        return prices!=null&&prices.has(item)?prices.get(item).getAsInt():0;
    }
    public JsonObject request(){
        var body=new JsonObject();body.addProperty("op",op);body.addProperty("item",item);if(op.equals("buy"))body.addProperty("price",price);return body;
    }
}
