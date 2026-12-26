package com.radargamer.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.*;
import android.widget.*;
import java.io.InputStream;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;

public class MainActivity extends Activity {
    // Para trocar ou adicionar fontes, edite esta lista: {nome, endereço do feed}
    private static final String[][] FEEDS = {
        {"IGN Brasil", "https://br.ign.com/feed.xml"},
        {"Eurogamer Portugal", "https://www.eurogamer.pt/feed"},
    };
    private static final long INTERVALO = 30 * 60 * 1000;

    static class Noticia {
        String titulo, link, fonte;
        long data;
        @Override public String toString() { return titulo + "\n" + fonte; }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Noticia> noticias = new ArrayList<>();
    private ArrayAdapter<Noticia> adapter;
    private Button botao;
    private boolean buscando;
    private final Runnable repetir = new Runnable() {
        public void run() { atualizar(); handler.postDelayed(this, INTERVALO); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setFitsSystemWindows(true);
        botao = new Button(this);
        botao.setOnClickListener(v -> atualizar());
        ListView lista = new ListView(this);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, noticias);
        lista.setAdapter(adapter);
        lista.setOnItemClickListener((p, v, i, id) -> {
            String link = noticias.get(i).link;
            if (!link.startsWith("http")) return;
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link))); }
            catch (Exception e) { Toast.makeText(this, "Nenhum navegador encontrado", Toast.LENGTH_SHORT).show(); }
        });
        tela.addView(botao);
        tela.addView(lista);
        setContentView(tela);
    }

    @Override protected void onResume() { super.onResume(); handler.post(repetir); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(repetir); }

    private void atualizar() {
        if (buscando) return;
        buscando = true;
        botao.setText("Atualizando…");
        new Thread(() -> {
            List<Noticia> novas = new ArrayList<>();
            int falhas = 0;
            for (String[] feed : FEEDS) {
                try { novas.addAll(ler(feed[0], feed[1])); }
                catch (Exception e) { falhas++; }
            }
            Collections.sort(novas, (x, y) -> Long.compare(y.data, x.data));
            int erros = falhas;
            handler.post(() -> {
                buscando = false;
                if (!novas.isEmpty()) {
                    noticias.clear();
                    noticias.addAll(novas);
                    adapter.notifyDataSetChanged();
                }
                botao.setText(novas.isEmpty() ? "Sem conexão com os feeds. Tentar de novo"
                        : erros > 0 ? "Atualizar (" + erros + " fonte falhou)" : "Atualizar notícias");
            });
        }).start();
    }

    private List<Noticia> ler(String fonte, String endereco) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(endereco).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 RadarGamer");
        List<Noticia> out = new ArrayList<>();
        try (InputStream in = c.getInputStream()) {
            Document d = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            NodeList itens = d.getElementsByTagName("item");
            if (itens.getLength() == 0) itens = d.getElementsByTagName("entry");
            for (int i = 0; i < itens.getLength(); i++) {
                Element e = (Element) itens.item(i);
                Noticia n = new Noticia();
                n.fonte = fonte;
                n.titulo = texto(e, "title");
                n.link = texto(e, "link");
                if (n.link.isEmpty() && e.getElementsByTagName("link").getLength() > 0)
                    n.link = ((Element) e.getElementsByTagName("link").item(0)).getAttribute("href");
                try {
                    n.data = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US)
                            .parse(texto(e, "pubDate")).getTime();
                } catch (Exception ignorada) { n.data = 0; }
                out.add(n);
            }
        }
        return out;
    }

    private String texto(Element e, String tag) {
        NodeList l = e.getElementsByTagName(tag);
        return l.getLength() == 0 ? "" : l.item(0).getTextContent().trim();
    }
}
