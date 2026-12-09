package studio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

public final class Reservas {
    public enum Situacao { CONFIRMADA, ESPERA }

    public record Aula(String id, String nome, Instant inicio, int capacidade) {
        public Aula {
            if (id == null || !id.matches("[a-z0-9-]{1,40}") || nome == null ||
                    nome.isBlank() || inicio == null || capacidade < 1) {
                throw new IllegalArgumentException("Aula inválida");
            }
        }
    }

    public record Quadro(Aula aula, int confirmadas, int espera) {
        public int vagas() {
            return aula.capacidade() - confirmadas;
        }
    }

    private static final class Turma {
        final Aula aula;
        final Set<String> confirmados = new HashSet<>();
        final LinkedHashSet<String> espera = new LinkedHashSet<>();

        Turma(Aula aula) {
            this.aula = aula;
        }

        Quadro quadro() {
            return new Quadro(aula, confirmados.size(), espera.size());
        }
    }

    private final Map<String, Turma> turmas = new LinkedHashMap<>();

    public Reservas(List<Aula> aulas) {
        for (Aula aula : aulas) {
            if (turmas.putIfAbsent(aula.id(), new Turma(aula)) != null) {
                throw new IllegalArgumentException("ID de aula duplicado");
            }
        }
    }

    public List<Quadro> listar() {
        var lista = new ArrayList<Quadro>();
        for (Turma turma : turmas.values()) {
            synchronized (turma) {
                lista.add(turma.quadro());
            }
        }
        return List.copyOf(lista);
    }

    public Situacao reservar(String aula, String aluno) {
        validarAluno(aluno);
        Turma turma = localizar(aula);
        synchronized (turma) {
            if (turma.confirmados.contains(aluno)) return Situacao.CONFIRMADA;
            if (turma.espera.contains(aluno)) return Situacao.ESPERA;
            if (turma.confirmados.size() < turma.aula.capacidade()) {
                turma.confirmados.add(aluno);
                return Situacao.CONFIRMADA;
            }
            turma.espera.add(aluno);
            return Situacao.ESPERA;
        }
    }

    public Situacao consultar(String aula, String aluno) {
        validarAluno(aluno);
        Turma turma = localizar(aula);
        synchronized (turma) {
            if (turma.confirmados.contains(aluno)) return Situacao.CONFIRMADA;
            if (turma.espera.contains(aluno)) return Situacao.ESPERA;
            throw new NoSuchElementException("Reserva não encontrada");
        }
    }

    public void cancelar(String aula, String aluno) {
        validarAluno(aluno);
        Turma turma = localizar(aula);
        synchronized (turma) {
            if (turma.confirmados.remove(aluno)) {
                if (!turma.espera.isEmpty()) turma.confirmados.add(turma.espera.removeFirst());
            } else {
                turma.espera.remove(aluno);
            }
        }
    }

    private Turma localizar(String id) {
        Turma turma = turmas.get(id);
        if (turma == null) throw new NoSuchElementException("Aula não encontrada");
        return turma;
    }

    private static void validarAluno(String aluno) {
        if (aluno == null || !aluno.matches("[a-zA-Z0-9_-]{1,40}")) {
            throw new IllegalArgumentException("Use um ID de aluno com até 40 letras, números, hífens ou sublinhados");
        }
    }
}
