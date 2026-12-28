package ru.tovarpro.app

import android.os.Bundle
import android.graphics.Bitmap
import android.net.Uri
import android.content.Context
import java.io.File
import java.io.FileOutputStream
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.Locale

private val Bg = Color(0xFF10151D)
private val Panel = Color(0xFF1B2532)
private val Blue = Color(0xFF4D9EFF)
private val Muted = Color(0xFF9BAABD)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("tovar_pro_settings", MODE_PRIVATE)
        setContent {
            var dark by remember { mutableStateOf(prefs.getBoolean("darkTheme", true)) }
            var packages by remember { mutableStateOf(prefs.getBoolean("packagesEnabled", true)) }
            TovarTheme(dark) {
                TovarApp(
                    darkTheme = dark,
                    packagesEnabled = packages,
                    onDarkThemeChange = {
                        dark = it
                        prefs.edit().putBoolean("darkTheme", it).apply()
                    },
                    onPackagesChange = {
                        packages = it
                        prefs.edit().putBoolean("packagesEnabled", it).apply()
                    }
                )
            }
        }
    }
}
@Composable
private fun TovarTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) {
        darkColorScheme(primary = Blue, background = Bg, surface = Panel)
    } else {
        lightColorScheme(
            primary = Color(0xFF1769AA),
            background = Color(0xFFF2F5F9),
            surface = Color.White
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}
private data class Product(val id:Int, val name:String, val sku:String, val barcode:String, val unit:String,
                           val qty:Int, val buy:Double, val sell:Double, val photoPath:String? = null)

private fun loadProducts(c:Context):List<Product> {
    return try {
    val raw=c.getSharedPreferences("tovar_pro",0).getString("products",null) ?: return emptyList()
    val a=JSONArray(raw)
    (0 until a.length()).map { i ->
        val o=a.getJSONObject(i)
        Product(o.getInt("id"),o.getString("name"),o.optString("sku"),o.optString("barcode"),
            o.getString("unit"),o.getInt("qty"),o.getDouble("buy"),o.getDouble("sell"),
            o.optString("photo").takeIf { it.isNotBlank() })
    }
    } catch (_:Exception) { emptyList() }
}

private fun saveProducts(c:Context, ps:List<Product>) {
    val a=JSONArray()
    ps.forEach { p -> a.put(JSONObject().apply {
        put("id",p.id); put("name",p.name); put("sku",p.sku); put("barcode",p.barcode)
        put("unit",p.unit); put("qty",p.qty); put("buy",p.buy); put("sell",p.sell)
        put("photo",p.photoPath ?: "")
    }) }
    c.getSharedPreferences("tovar_pro",0).edit().putString("products",a.toString()).apply()
}
private fun copyPhoto(c:Context,u:Uri):String? {
    return try {
        val f=File(c.filesDir,"photo_${System.currentTimeMillis()}.jpg")
        val input=c.contentResolver.openInputStream(u) ?: return null
        input.use { stream -> f.outputStream().use { stream.copyTo(it) } }
        f.absolutePath
    } catch (_:Exception) { null }
}
private fun savePhoto(c:Context,b:Bitmap):String? = try {
    val f=File(c.filesDir,"photo_${System.currentTimeMillis()}.jpg")
    FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.JPEG,90,it) }
    f.absolutePath
} catch (_:Exception) { null }

@Composable
private fun TovarApp(
    darkTheme: Boolean,
    packagesEnabled: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    onPackagesChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var page by remember { mutableStateOf("Главная") }
    var products by remember { mutableStateOf(loadProducts(context).ifEmpty { listOf(
        Product(1,"Демонстрационный товар А","ART-001","460000000001","шт.",24,450.0,650.0),
        Product(2,"Демонстрационный товар Б","ART-002","460000000002","упак.",12,120.0,190.0)
    ) }) }
    var newPhoto by remember { mutableStateOf<String?>(null) }
    var photoTarget by remember { mutableStateOf<Int?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val path=copyPhoto(context,uri)
            if (path != null) {
                val target=photoTarget
                if (target == null) newPhoto=path
                else { products=products.map { if(it.id==target) it.copy(photoPath=path) else it }; saveProducts(context,products); photoTarget=null }
            }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            val path=savePhoto(context,bitmap)
            if (path != null) {
                val target=photoTarget
                if (target == null) newPhoto=path
                else { products=products.map { if(it.id==target) it.copy(photoPath=path) else it }; saveProducts(context,products); photoTarget=null }
            }
        }
    }
    var showAdd by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val qty = products.sumOf { it.qty }
    val cost = products.sumOf { it.qty * it.buy }
    Scaffold(containerColor=MaterialTheme.colorScheme.background, bottomBar={
        NavigationBar(containerColor=MaterialTheme.colorScheme.surface) {
            listOf("Главная","Товары","Операции","Отчёты","Ещё").forEach { item ->
                NavigationBarItem(selected=page==item,onClick={page=item},
                    icon={ Icon(when(item) {
                        "Главная"->Icons.Default.Home; "Товары"->Icons.Default.Inventory2
                        "Операции"->Icons.Default.SwapHoriz; "Отчёты"->Icons.Default.BarChart
                        else->Icons.Default.Settings
                    },contentDescription=item) },label={Text(item)})
            }
        }
    }, floatingActionButton={
        if(page=="Товары") FloatingActionButton(onClick={showAdd=true},containerColor=Blue) {
            Icon(Icons.Default.Add,contentDescription="Добавить товар")
        }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ТОВАР PRO",fontSize=24.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onBackground)
                    Text("МОЙ СКЛАД",fontSize=11.sp,color=Muted)
                }
                IconButton(onClick={page="Товары"}) { Icon(Icons.Default.QrCodeScanner,null,tint=Blue) }
            }
            Spacer(Modifier.height(18.dp))
            when(page) {
                "Главная" -> {
                    Text("Обзор склада",fontSize=20.sp,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Metric("Позиций",products.size.toString(),Modifier.weight(1f))
                        Metric("Единиц",qty.toString(),Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Metric("Закупочная стоимость остатков",money(cost),Modifier.fillMaxWidth())
                    Spacer(Modifier.height(18.dp))
                    Text("Быстрые действия",fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Quick("Товары",Modifier.weight(1f)){page="Товары"}
                        Quick("Операции",Modifier.weight(1f)){page="Операции"}
                    }
                    Spacer(Modifier.height(18.dp))
                    Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                        Text("Первый прототип интерфейса. Следующий этап — постоянная база данных и проведение операций.",
                            Modifier.padding(14.dp),color=Muted,fontSize=12.sp)
                    }
                }
                "Товары" -> {
                    OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),
                        placeholder={Text("Название, артикул или штрихкод")},
                        leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true)
                    Spacer(Modifier.height(10.dp))
                    val filtered=products.filter { it.name.contains(search,true)||it.sku.contains(search,true)||it.barcode.contains(search) }
                    LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        items(filtered,key={it.id}) { p ->
                            Card(Modifier.clickable { photoTarget=p.id },colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                                    if (p.photoPath != null && File(p.photoPath).exists()) {
                                        AsyncImage(File(p.photoPath), "Фото товара", Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)), contentScale=ContentScale.Crop)
                                    } else Icon(Icons.Default.Inventory2,null,tint=Blue,modifier=Modifier.size(36.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(p.name,fontWeight=FontWeight.SemiBold)
                                        Text("${p.sku} · ${p.qty} ${p.unit}",color=Muted,fontSize=12.sp)
                                        Text("Закупка ${money(p.buy)} · Продажа ${money(p.sell)}",color=Muted,fontSize=11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                "Операции" -> {
                    Text("Операции",fontSize=20.sp,fontWeight=FontWeight.SemiBold)
                    listOf("Приход товара","Продажа","Инвентаризация").forEach {
                        Card(Modifier.fillMaxWidth().padding(top=9.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                            Text(it,Modifier.padding(16.dp),fontWeight=FontWeight.Medium)
                        }
                    }
                    Text("Формы проведения операций будут добавлены следующим этапом.",Modifier.padding(top=12.dp),color=Muted,fontSize=12.sp)
                }
                "Отчёты" -> {
                    Text("Отчёты",fontSize=20.sp,fontWeight=FontWeight.SemiBold)
                    Metric("Позиций товаров",products.size.toString(),Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp)); Metric("Остаток, единиц",qty.toString(),Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp)); Metric("Закупочная стоимость",money(cost),Modifier.fillMaxWidth())
                }
                else -> {
                    Text("Настройки",fontSize=20.sp,fontWeight=FontWeight.SemiBold)
                    Card(
                        Modifier.fillMaxWidth().padding(top=10.dp),
                        colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment=Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Тёмная тема", fontWeight=FontWeight.Medium)
                                Text("Светлое или тёмное оформление", color=Muted, fontSize=12.sp)
                            }
                            Switch(checked=darkTheme, onCheckedChange=onDarkThemeChange)
                        }
                    }
                    Card(
                        Modifier.fillMaxWidth().padding(top=8.dp),
                        colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment=Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Единица «упаковка»", fontWeight=FontWeight.Medium)
                                Text("Показывать упаковки при добавлении товара", color=Muted, fontSize=12.sp)
                            }
                            Switch(checked=packagesEnabled, onCheckedChange=onPackagesChange)
                        }
                    }
                    listOf(
                        "Один склад",
                        "Один пользователь",
                        "Рубли",
                        "Только целые количества",
                        "Локальная работа без интернета",
                        "Резервное копирование — в разработке",
                        "Уведомления об остатках — в разработке",
                        "Синхронизация — в будущей версии"
                    ).forEach {
                        Card(
                            Modifier.fillMaxWidth().padding(top=8.dp),
                            colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)
                        ) {
                            Text(it,Modifier.padding(13.dp),fontSize=13.sp)
                        }
                    }
                }
            }
        }
    }
    if(showAdd) AddProductDialog(
        photoPath=newPhoto,
        packagesEnabled=packagesEnabled,
        onGallery={gallery.launch("image/*")},
        onCamera={camera.launch(null)},
        onDismiss={showAdd=false},
        onSave={name,sku,barcode,unit,q,b,s ->
            products=products+Product((products.maxOfOrNull{it.id}?:0)+1,name,sku,barcode,unit,q,b,s,newPhoto)
            saveProducts(context,products)
            newPhoto=null
            showAdd=false
        }
    )
    if(photoTarget != null) AlertDialog(
        onDismissRequest={photoTarget=null},
        title={Text("Фото товара")},
        text={Text("Выбери новое фото из галереи или сделай снимок камерой.")},
        confirmButton={TextButton(onClick={gallery.launch("image/*")}){Text("Галерея")}},
        dismissButton={Row {
            TextButton(onClick={camera.launch(null)}){Text("Камера")}
            TextButton(onClick={photoTarget=null}){Text("Закрыть")}
        }}
    )
}
@Composable private fun Metric(label:String,value:String,modifier:Modifier=Modifier) {
    Card(modifier,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=RoundedCornerShape(15.dp)) {
        Column(Modifier.padding(14.dp)) { Text(label,color=Muted,fontSize=12.sp); Spacer(Modifier.height(6.dp)); Text(value,fontSize=22.sp,fontWeight=FontWeight.Bold) }
    }
}
@Composable private fun Quick(label:String,modifier:Modifier,onClick:()->Unit) {
    Card(modifier.clickable(onClick=onClick),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
        Text(label,Modifier.fillMaxWidth().padding(18.dp),fontWeight=FontWeight.SemiBold)
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddProductDialog(
    photoPath:String?,
    packagesEnabled:Boolean,
    onGallery:()->Unit,
    onCamera:()->Unit,
    onDismiss:()->Unit,
    onSave:(String,String,String,String,Int,Double,Double)->Unit
) {
    var name by remember{mutableStateOf("")}; var sku by remember{mutableStateOf("")}
    var barcode by remember{mutableStateOf("")}; var unit by remember{mutableStateOf("шт.")}
    var qty by remember{mutableStateOf("0")}; var buy by remember{mutableStateOf("0")}
    var sell by remember{mutableStateOf("0")}; var error by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Новый товар")},text={
        Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
            if(photoPath != null && File(photoPath).exists()) AsyncImage(File(photoPath),"Выбранное фото",Modifier.fillMaxWidth().height(120.dp),contentScale=ContentScale.Fit)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick=onGallery,modifier=Modifier.weight(1f)){Text("Из галереи")}
                OutlinedButton(onClick=onCamera,modifier=Modifier.weight(1f)){Text("Камера")}
            }
            OutlinedTextField(name,{name=it},label={Text("Название *")},singleLine=true)
            OutlinedTextField(sku,{sku=it},label={Text("Артикул")},singleLine=true)
            OutlinedTextField(barcode,{barcode=it},label={Text("Штрихкод")},singleLine=true)
            var expanded by remember{mutableStateOf(false)}
            ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=!expanded}) {
                OutlinedTextField(unit,{},readOnly=true,label={Text("Единица измерения")},modifier=Modifier.menuAnchor().fillMaxWidth())
                ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                    (listOf("шт.","кг","л","м") + if(packagesEnabled) listOf("упак.") else emptyList())
                        .forEach { DropdownMenuItem(text={Text(it)},onClick={unit=it;expanded=false}) }
                }
            }
            OutlinedTextField(qty,{qty=it.filter(Char::isDigit)},label={Text("Начальный остаток")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            OutlinedTextField(buy,{buy=it.replace(',','.')},label={Text("Закупочная цена, ₽")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
            OutlinedTextField(sell,{sell=it.replace(',','.')},label={Text("Цена продажи, ₽")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
            if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={TextButton(onClick={
        val q=qty.toIntOrNull(); val b=buy.toDoubleOrNull(); val s=sell.toDoubleOrNull()
        if(name.isBlank()) error="Укажи название товара"
        else if(q==null||b==null||s==null||b<0||s<0) error="Проверь количество и цены"
        else onSave(name.trim(),sku.trim(),barcode.trim(),unit,q,b,s)
    }){Text("Сохранить")}},dismissButton={TextButton(onClick=onDismiss){Text("Отмена")}})
}
private fun money(v:Double)=NumberFormat.getNumberInstance(Locale("ru","RU")).format(v)+" ₽"
