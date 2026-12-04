package br.edu.srag.service;

import br.edu.srag.excecao.Erros;
import br.edu.srag.repository.CasoRepository;
import br.edu.srag.repository.OperacaoRepository;
import br.edu.srag.repository.UsuarioRepository;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import com.nimbusds.jose.JOSEException;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Regras de autenticação: confere e-mail e senha com BCrypt sem revelar se a conta existe, bloqueia
 * tentativas em excesso, recusa contas desativadas, emite o par de tokens e registra tudo na trilha
 * de auditoria (nunca a senha). Também cria as contas iniciais a partir do ambiente.
 */
@Service
public class SessaoService {
    private final UsuarioRepository usuarios;
    private final OperacaoRepository operacoes;
    private final BCryptPasswordEncoder bcrypt;
    private final TokenService renovacoes;
    private final String hashFicticio;

    /** Falhas seguidas do mesmo e-mail vindas do mesmo endereço antes do bloqueio (e-mail + IP). */
    private static final int MAX_FALHAS_ORIGEM = 5;
    /**
     * Falhas do mesmo e-mail somando todos os endereços. É bem mais alto que o limite por origem: assim, quem
     * erra a senha de outra pessoa de um único IP só tranca a si mesmo, e quem tenta uma conta a partir de
     * muitos IPs ainda esbarra neste teto.
     */
    private static final int MAX_FALHAS_CONTA = 30;
    private static final long BLOQUEIO_MS = 5 * 60_000L;
    /** Teto de e-mails com falhas registradas. Sem ele, e-mails inventados em série encheriam a memória. */
    private static final int MAX_REGISTROS_FALHA = 10_000;
    private final java.util.concurrent.ConcurrentHashMap<String, long[]> falhasOrigem = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.ConcurrentHashMap<String, long[]> falhasConta = new java.util.concurrent.ConcurrentHashMap<>();

    /** Há bloqueio quando a chave atingiu o máximo de falhas e a última foi há menos que o tempo de bloqueio. */
    public static boolean bloqueado(java.util.concurrent.ConcurrentHashMap<String, long[]> mapa, String chave, int maximo, long agora) {
        var estado = mapa.get(chave);
        return estado != null && estado[0] >= maximo && agora - estado[1] < BLOQUEIO_MS;
    }

    /** Soma uma falha. A contagem recomeça em 1 quando a falha anterior foi há mais que o tempo de bloqueio. */
    public static void registrarFalha(java.util.concurrent.ConcurrentHashMap<String, long[]> mapa, String chave, long agora) {
        podarFalhas(mapa, agora, MAX_REGISTROS_FALHA);
        mapa.merge(chave, new long[]{1, agora}, (a, b) -> new long[]{b[1] - a[1] >= BLOQUEIO_MS ? 1 : a[0] + 1, b[1]});
    }

    /**
     * Mantém o mapa de falhas dentro do teto: primeiro descarta o que já expirou e, se ainda estiver cheio,
     * remove os registros mais antigos (10% do teto). CasoRepository recentes, que sustentam bloqueios ativos, ficam.
     */
    public static void podarFalhas(java.util.concurrent.ConcurrentHashMap<String, long[]> mapa, long agora, int maximo) {
        if (mapa.size() < maximo) return;
        mapa.entrySet().removeIf(e -> agora - e.getValue()[1] >= BLOQUEIO_MS);
        if (mapa.size() < maximo) return;
        mapa.entrySet().stream()
            .sorted(java.util.Comparator.comparingLong(e -> e.getValue()[1]))
            .limit(Math.max(1, maximo / 10))
            .map(java.util.Map.Entry::getKey)
            .toList()
            .forEach(mapa::remove);
    }

    public SessaoService(UsuarioRepository usuarios, OperacaoRepository operacoes, BCryptPasswordEncoder bcrypt, TokenService renovacoes) {
        this.usuarios = usuarios;
        this.operacoes = operacoes;
        this.bcrypt = bcrypt;
        this.renovacoes = renovacoes;
        this.hashFicticio = bcrypt.encode(UUID.randomUUID().toString());
    }

    /** Cria o operador e o gestor iniciais quando a senha vem do ambiente e a conta ainda não existe. */
    public void provisionar(Environment env) {
        for (String perfil : new String[]{"OPERADOR", "GESTOR"}) {
            String email = env.getProperty("SRAG_" + perfil + "_EMAIL", perfil.toLowerCase(Locale.ROOT) + "@demo.local")
                              .trim().toLowerCase(Locale.ROOT);
            String senha = env.getProperty("SRAG_" + perfil + "_SENHA", "");
            if (usuarios.buscar(email).isPresent() || senha.isBlank()) continue;
            if (senha.length() < 12 || senha.getBytes(StandardCharsets.UTF_8).length > 72)
                throw new IllegalArgumentException("A senha inicial deve ter pelo menos 12 caracteres e até 72 bytes.");
            usuarios.adicionar(email, bcrypt.encode(senha), perfil);
        }
    }

    public TokenService.Par entrar(String emailInformado, String senha, String ip) throws JOSEException {
        String email = emailInformado.trim().toLowerCase(Locale.ROOT);
        String origem = email + "|" + ip;
        long agora = System.currentTimeMillis();
        if (bloqueado(falhasOrigem, origem, MAX_FALHAS_ORIGEM, agora) || bloqueado(falhasConta, email, MAX_FALHAS_CONTA, agora))
            throw new Erros.MuitasTentativas("Muitas tentativas. Aguarde alguns minutos.");
        var encontrado = usuarios.buscar(email);
        boolean valido = senha.getBytes(StandardCharsets.UTF_8).length <= 72
            && bcrypt.matches(senha, encontrado.map(u -> u.senha()).orElse(hashFicticio));
        boolean ativo = encontrado.map(UsuarioRepository.Usuario::ativo).orElse(false);
        if (!valido || !ativo) {
            // A trilha guarda o motivo, mas a resposta é sempre a mesma, para não revelar quais contas existem.
            operacoes.registrar("LOGIN_FALHA","SESSAO",encontrado.map(UsuarioRepository.Usuario::id).orElse(null),
                encontrado.map(UsuarioRepository.Usuario::id).orElse(null),
                encontrado.isEmpty() ? "e-mail desconhecido" : !ativo && valido ? "usuário desativado" : "senha incorreta");
            registrarFalha(falhasOrigem, origem, agora);
            registrarFalha(falhasConta, email, agora);
            throw new Erros.NaoAutenticado("E-mail ou senha inválidos.");
        }
        falhasOrigem.remove(origem);
        var u = encontrado.get();
        operacoes.registrar("LOGIN_OK","SESSAO",u.id(),u.id(),null);
        return renovacoes.emitir(u);
    }

    public TokenService.Par renovar(String refreshToken) throws JOSEException { return renovacoes.renovar(refreshToken); }

    public void encerrar(String refreshToken) { renovacoes.encerrar(refreshToken); }
}
