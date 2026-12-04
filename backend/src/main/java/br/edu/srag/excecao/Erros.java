package br.edu.srag.excecao;



/** Exceções de domínio. A tradução para HTTP fica toda em {@link Tratamento}. */
public final class Erros {
    private Erros() {}

    /** Dados da requisição inválidos (HTTP 400). */
    public static class Invalido extends RuntimeException {
        public Invalido(String mensagem) { super(mensagem); }
    }
    /** Credenciais ausentes ou incorretas (HTTP 401). */
    public static class NaoAutenticado extends RuntimeException {
        public NaoAutenticado(String mensagem) { super(mensagem); }
    }
    /** Recurso inexistente ou de outro solicitante (HTTP 404). */
    public static class NaoEncontrado extends RuntimeException {
        public NaoEncontrado(String mensagem) { super(mensagem); }
    }
    /** Operação incompatível com o estado atual do recurso (HTTP 409). */
    public static class Conflito extends RuntimeException {
        public Conflito(String mensagem) { super(mensagem); }
    }
    /** Limite de tentativas excedido (HTTP 429). */
    public static class MuitasTentativas extends RuntimeException {
        public MuitasTentativas(String mensagem) { super(mensagem); }
    }
}
