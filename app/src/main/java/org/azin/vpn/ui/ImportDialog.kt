package org.azin.vpn.ui

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import org.azin.vpn.R
import org.azin.vpn.domain.ProxyProtocol

@Composable internal fun SecretField(value:String,change:(String)->Unit,label:Int){OutlinedTextField(value,change,label={Text(stringResource(label))},visualTransformation=PasswordVisualTransformation(),singleLine=true,textStyle=LocalTextStyle.current.copy(textDirection=TextDirection.Ltr),modifier=Modifier.fillMaxWidth())}
@Composable internal fun ImportDialog(busy:Boolean,dismiss:()->Unit,scan:()->Unit,onImport:(String,()->Unit)->Unit){
    val ctx=LocalContext.current;var manual by remember{mutableStateOf(false)};var raw by remember{mutableStateOf("")};var protocol by remember{mutableStateOf(ProxyProtocol.VLESS)};var name by remember{mutableStateOf("")};var host by remember{mutableStateOf("")};var port by remember{mutableStateOf("443")};var credential by remember{mutableStateOf("")};var method by remember{mutableStateOf("aes-256-gcm")};var options by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest={if(!busy)dismiss()},title={Text(stringResource(R.string.ui_add_server))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){FilterChip(!manual,{manual=false},{Text(stringResource(R.string.ui_link))});FilterChip(manual,{manual=true},{Text(stringResource(R.string.ui_manual))})}
        if(!manual){SecretField(raw,{raw=it.take(16384)},R.string.vpn_link);OutlinedButton(onClick={val clip=ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager;val value=clip.primaryClip?.takeIf{it.itemCount>0}?.getItemAt(0)?.text?.toString();if(value.isNullOrBlank())Toast.makeText(ctx,R.string.ui_clipboard_empty,Toast.LENGTH_SHORT).show()else raw=value.take(16384)},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.ui_paste))};OutlinedButton(onClick={dismiss();scan()},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.ui_scan))}}
        else{Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){ProxyProtocol.entries.forEach{p->FilterChip(protocol==p,{protocol=p},{Text(p.name)})}};OutlinedTextField(name,{name=it.take(160)},label={Text(stringResource(R.string.ui_name))},singleLine=true);OutlinedTextField(host,{host=it.take(253)},label={Text(stringResource(R.string.ui_host))},singleLine=true,textStyle=LocalTextStyle.current.copy(textDirection=TextDirection.Ltr));OutlinedTextField(port,{port=it.filter(Char::isDigit).take(5)},label={Text(stringResource(R.string.ui_port))},singleLine=true);SecretField(credential,{credential=it.take(2048)},R.string.ui_credential);if(protocol==ProxyProtocol.SHADOWSOCKS)OutlinedTextField(method,{method=it.take(64)},label={Text(stringResource(R.string.ui_method))},singleLine=true);SecretField(options,{options=it.take(8192)},R.string.ui_options)}
    }},confirmButton={Button(enabled=!busy&&(if(manual)host.isNotBlank()&&credential.isNotBlank()&&(port.toIntOrNull() ?: 0) in 1..65535 else raw.isNotBlank()),onClick={val link=if(manual)makeLink(protocol,name,host,port,credential,method,options)else raw;onImport(link){dismiss()} }){Text(stringResource(R.string.ui_save))}},dismissButton={TextButton(onClick=dismiss,enabled=!busy){Text(stringResource(R.string.ui_cancel))}})
}
private fun makeLink(p:ProxyProtocol,name:String,host:String,port:String,credential:String,method:String,options:String):String{
    val h=host.trim().removePrefix("[").removeSuffix("]").let{if(':' in it)"[$it]" else it}
    val secret=if(p==ProxyProtocol.SHADOWSOCKS)Uri.encode(method)+":"+Uri.encode(credential) else Uri.encode(credential)
    val query=options.trim().removePrefix("?").takeIf{it.isNotBlank()}?.let{"?$it"}.orEmpty()
    return "${p.scheme}://$secret@$h:$port$query#${Uri.encode(name.trim())}"
}
