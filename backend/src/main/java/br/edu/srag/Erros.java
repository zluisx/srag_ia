package br.edu.srag;

/** Exceções de domínio. A tradução para HTTP fica toda em {@link Tratamento}. */
final class Erros {
    private Erros() {}

    /** Dados da requisição inválidos (HTTP 400). */
    static class Invalido extends RuntimeException {
        Invalido(String mensagem) { super(mensagem); }
    }
    /** Credenciais ausentes ou incorretas (HTTP 401). */
    static class NaoAutenticado extends RuntimeException {
        NaoAutenticado(String mensagem) { super(mensagem); }
    }
    /** Recurso inexistente ou de outro solicitante (HTTP 404). */
    static class NaoEncontrado extends RuntimeException {
        NaoEncontrado(String mensagem) { super(mensagem); }
    }
    /** Operação incompatível com o estado atual do recurso (HTTP 409). */
    static class Conflito extends RuntimeException {
        Conflito(String mensagem) { super(mensagem); }
    }
    /** Limite de tentativas excedido (HTTP 429). */
    static class MuitasTentativas extends RuntimeException {
        MuitasTentativas(String mensagem) { super(mensagem); }
    }
}
