package minifun;
import minifun.MiniFun.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Map.*;
import java.util.Set;

public class TypeChecker {

    private boolean isSameType(Type t1, Type t2)
    {
        return t1.equals(t2);
    }
    private int freshCounter = 0;

    //Coppia di ritorno dell'Algoritmo W
    public record InferResult(Type type, Substitution subst) {}

     // avvia l'inferenza tramite Algoritmo W e restituisce il monotipo risolto S(tau).

    public Type check(Expr expr, TypeEnvironment gamma) {
        freshCounter = 0;
        InferResult result = infer(expr, gamma);
        return result.subst().apply(result.type());
    }


    // Genera una nuova variabile di tipo fresche (t0, t1, ecc)
    public VarType freshTypeVar()
    {
        return new VarType("t" + (freshCounter++));
    }

    // Sostituisce tutte le variabili legate di pt con variabili fresche
    // es. inst(forall a, b . a -> b) = t0 -> t1
    public Type inst(PolyType pt)
    {
        if(pt.quantifiedVars().isEmpty()) return pt.monoType();

        Map<String, Type> freshMap = new HashMap<>();

        for(String var : pt.quantifiedVars()) {
            freshMap.put(var, freshTypeVar());
        }

        return new Substitution(freshMap).apply(pt.monoType());
    }

    // Quantifica universalmente su tutte le variabili libere di t che non compaiono libere in gamma:
    // FTV(t) \ FTV(gamma)
    public PolyType gener(TypeEnvironment gamma, Type t)
    {
        Set<String> freeMonoType = new HashSet<>(t.freeTypeVars());

        freeMonoType.removeAll(gamma.freeTypeVars());

        return new PolyType(freeMonoType, t);
    }

    private Substitution bindVar(VarType var, Type target) {
        // Caso in cui si prova a unificare una variabile di tipo con se stessa
        if (target instanceof VarType otherVar && var.name().equals(otherVar.name())) {
            return Substitution.empty();
        }
        //impedisce tipi ricorsivi infiniti come alpha = int -> alpha
        if (target.freeTypeVars().contains(var.name())) {
            throw new TypeException(
                    "Occurs check failed: recursive infinite type detected unifying '"
                            + var.name() + "' with '" + target + "'");
        }
        return Substitution.singleton(var.name(), target);
    }

    // Calcola la sostituzione più generale S tale che S(t1) = S(t2)
    // Se non può, lancia TypeException
    public Substitution unify(Type t1, Type t2)
    {
        if ( (t1 instanceof IntType && t2 instanceof IntType) || (t1 instanceof BoolType && t2 instanceof BoolType)) return Substitution.empty();

        if (t1 instanceof VarType vt1) return bindVar(vt1, t2);
        if (t2 instanceof VarType vt2) return bindVar(vt2, t1);

        if (t1 instanceof FunType f1 && t2 instanceof FunType f2) {
            Substitution s1 = unify(f1.left(), f2.left());                          // Check dominio
            Substitution s2 = unify(s1.apply(f1.right()), s1.apply(f2.right()));

            return s2.compose(s1);
        }

        throw new TypeException("Cannot unify incompatible types: "+ t1 + " and "+t2);
    }

    //Motore di inferenza: Algoritmo W
    public InferResult infer(Expr expr, TypeEnvironment gamma) {
        return switch (expr) {
            //Semplice numero, nulla da inferire
            case IntExpr ignored -> new InferResult(new IntType(), Substitution.empty());

            // Semplice booleano, nulla da inferire
            case BoolExpr ignored -> new InferResult(new BoolType(), Substitution.empty());

            // Variabile: si cerca la variabile nell'ambiente dei tipi. Se la variabile è un politipo, si fa subito una fotocopia con etichette nuove chiamando il metodo inst, in modo da poterla usare senza sporcare l'originale.
            case VarExpr v -> {
                PolyType sigma = gamma.lookupPoly(v.name());
                yield new InferResult(inst(sigma), Substitution.empty());
            }

            // Operazioni binarie
            case BinOpExpr b -> inferBinOp(b, gamma);

            /*
            If-Then-Else: si controlla prima la condizione e poi i rami then e else, propagando ogni volta le sostituzioni nell'ambiente (tramite composizione).
            Poi si unifica la condizione con bool e si unificano tra loro then ed else per garantire la compatibilità
             */
            case IfExpr i -> {
                InferResult r1 = infer(i.condition(), gamma);
                TypeEnvironment gamma1 = r1.subst().apply(gamma);

                InferResult r2 = infer(i.thenBranch(), gamma1);
                Substitution s21 = r2.subst().compose(r1.subst());
                TypeEnvironment gamma2 = s21.apply(gamma);

                InferResult r3 = infer(i.elseBranch(), gamma2);
                Substitution s32 = r3.subst().compose(r2.subst());

                Substitution s4 = unify(s32.apply(r1.type()), new BoolType());
                Substitution s5 = unify(
                        s4.compose(r3.subst()).apply(r2.type()),
                        s4.apply(r3.type())
                );

                Substitution totalSubst = s5.compose(s4).compose(r3.subst()).compose(s21);
                Type finalType = s5.compose(s4).apply(r3.type());
                yield new InferResult(finalType, totalSubst);
            }

            /*
             Funzioni anonime: assegna al parametro formale una variabile di tipo fresca, estende l'ambiente con il parametro e chiama ricorsivamente infer sul corpo della funzione.
             Al ritorno, applica la sostituzione sia al tipo del parametro che al tipo di ritorno, propagando così eventuali vincoli scoperti sul parametro dentro il corpo
             */
            case FunExpr f -> {
                Type paramType = (f.parameterType() != null) ? f.parameterType() : freshTypeVar();
                TypeEnvironment extended = gamma.extend(f.parameter(), PolyType.fromMono(paramType));
                InferResult bodyRes = infer(f.body(), extended);

                Type inferredFun = new FunType(
                        bodyRes.subst().apply(paramType),
                        bodyRes.subst().apply(bodyRes.type())
                );
                yield new InferResult(inferredFun, bodyRes.subst());
            }

            /* Applicazione di funzione (esempio f arg). Analizza prima la funzione f ottenendo la sostituzione S1, aggiorna l'ambiente applicandogli S1 e poi analizza arg ottenendo S2, dopodichè crea una variabile fresca t_1 per il tipo di ritorno.
                Infine chiede ad unify se il tipo di f riesce a combaciare con una funzione che prende arg e restituisce t_1. Se sì, unify riempie t_1 con la risposta corretta.
             */
            case AppExpr a -> {
                InferResult r1 = infer(a.function(), gamma);
                InferResult r2 = infer(a.arg(), r1.subst().apply(gamma));
                Type returnVar = freshTypeVar();

                Substitution s3 = unify(
                        r2.subst().apply(r1.type()),
                        new FunType(r2.type(), returnVar)
                );

                Substitution totalSubst = s3.compose(r2.subst()).compose(r1.subst());
                yield new InferResult(s3.apply(returnVar), totalSubst);
            }

            /*
            Espressione Let (esempio let x = valore in corpo): Qui è dove nasce il polimorfismo. Analizza prima valore e ottiene la sostituzione S1. Aggiorna l'ambiente dei tipi applicandogli S1 e chiama gener per per trasformare le variabili libere locali in
            un politipo. Infine estende l'ambiente con questo nuovo politipo e inferisce il corpo del let, ottenendo la sostituzione S2. Ritorna la composizione S2S1
             */
            case LetExpr l -> {
                InferResult r1 = infer(l.value(), gamma);
                TypeEnvironment gamma1 = r1.subst().apply(gamma);
                PolyType generalized = gener(gamma1, r1.subst().apply(r1.type()));

                InferResult r2 = infer(l.body(), gamma1.extend(l.varName(), generalized));
                yield new InferResult(r2.type(), r2.subst().compose(r1.subst()));
            }

            //LetFun (Funzioni ricorsive, con supporto opzionale ad annotazioni e polimorfismo in body)
            case LetFunExpr lf -> inferLetFun(lf, gamma);

            default -> throw new RuntimeException("Node not supported by the TypeChecker: " + expr);
        };
    }

    /*
        Determina il tipo atteso per gli operandi in base all'operazione e il tipo di ritorno. Inferisce in sequenza l'operando sinistro e quello destro, unifica entrambi i risultati con il tipo atteso e restituisce il tipo dell'operatore
     */
    private InferResult inferBinOp(BinOpExpr b, TypeEnvironment gamma) {
        Type expectedOperandType;
        Type returnType;

        switch (b.op()) {
            case "+", "-", "*" -> {
                expectedOperandType = new IntType();
                returnType = new IntType();
            }
            case "==", "<" -> {
                expectedOperandType = new IntType();
                returnType = new BoolType();
            }
            default -> throw new TypeException("Unknown operator: " + b.op());
        }

        InferResult r1 = infer(b.left(), gamma);
        InferResult r2 = infer(b.right(), r1.subst().apply(gamma));

        Substitution s3 = unify(r2.subst().apply(r1.type()), expectedOperandType);
        Substitution s4 = unify(s3.apply(r2.type()), expectedOperandType);

        Substitution totalSubst = s4.compose(s3).compose(r2.subst()).compose(r1.subst());
        return new InferResult(returnType, totalSubst);
    }

    /*
        Data un'espressione letfun f [: T] = funbody in body in un ambiente gamma:
        1. l'algoritmo fa un'ipotesi iniziale sul tipo di f: crea due variabil di tipo fresche t_1 e t_2 e ipotizza che f abbia tipo provvisorio T_provv = t_1 -> t_2
           Se c'è un'annotazione esplicita (ad esempio T) verifica che T sia un tipo funzione e usa T_provv = T
           Estende poi l'ambiente di tipi con questo nuovo tipo assunto (ottenendo un nuovo ambiente che chiamiamo rec_gamma)
        2. inferisce il corpo della funnzione funbody chiamando ricorsivamente infer(funbody, rec_gamma) ottenendo una sostituzione S1 e il tipo effettivamente inferito T_functiobody
        3. unifica il tipo ipotizzato e aggiornato con S1 con quello appena inferito ottenendo S2 = unify(S1(T_provv, T_functionbody)
           compone S2 e S1 ottenendo Sfun, dunque il tipo definitivo della funzione è T_f = Sfun(T_provv)
        4. Aggiorna l'ambiente di tipi originale con i vincoli appena scoperti (applica Sfun a gamma) ottenendo gamma'
           generalizza il tipo della funzione T_f tramite gener per quantificare universalmente tutte le variabili libere rimaste in T_f, ottenendo il relativo politipo sigma_f
        5. estende gamma' con il politipo sigma_f e inferisce body, ottenendo la coppia (S3, T_result)
           compone S3 con Sfun e restituisce la coppia (S3Sfun, T_res)
     */
    private InferResult inferLetFun(LetFunExpr lf, TypeEnvironment gamma) {
        //variabile fresca per la funzione ricorsiva (oppure annotazione esplicita se presente)
        Type funVar = (lf.parameterType() != null) ? lf.parameterType() : freshTypeVar();

        if (lf.funBody() instanceof FunExpr funExpr) {
            //variabile fresca per il parametro formale (oppure annotazione esplicita se presente)
            Type paramVar = (funExpr.parameterType() != null) ? funExpr.parameterType() : freshTypeVar();

            TypeEnvironment recGamma = gamma
                    .extend(lf.funName(), PolyType.fromMono(funVar))
                    .extend(funExpr.parameter(), PolyType.fromMono(paramVar));

            InferResult r1 = infer(funExpr.body(), recGamma);

            Type expectedFunType = new FunType(
                    r1.subst().apply(paramVar),
                    r1.subst().apply(r1.type())
            );
            Substitution s2 = unify(r1.subst().apply(funVar), expectedFunType);
            Substitution s21 = s2.compose(r1.subst());

            TypeEnvironment gammaAfter = s21.apply(gamma);
            Type resolvedFunType = s21.apply(funVar);
            PolyType polyFun = gener(gammaAfter, resolvedFunType);

            InferResult r3 = infer(lf.body(), gammaAfter.extend(lf.funName(), polyFun));
            return new InferResult(r3.type(), r3.subst().compose(s21));
        }

        //Caso in cui funBody non è un nodo FunExpr diretto
        TypeEnvironment recGamma = gamma.extend(lf.funName(), PolyType.fromMono(funVar));
        InferResult r1 = infer(lf.funBody(), recGamma);
        Substitution s2 = unify(r1.subst().apply(funVar), r1.type());
        Substitution s21 = s2.compose(r1.subst());

        //Garantisce che il simbolo definito da letfun abbia comunque un tipo funzione
        Substitution sFunCheck = unify(s21.apply(funVar), new FunType(freshTypeVar(), freshTypeVar()));
        Substitution sTotalPre = sFunCheck.compose(s21);

        TypeEnvironment gammaAfter = sTotalPre.apply(gamma);
        PolyType polyFun = gener(gammaAfter, sTotalPre.apply(funVar));

        InferResult r3 = infer(lf.body(), gammaAfter.extend(lf.funName(), polyFun));
        return new InferResult(r3.type(), r3.subst().compose(sTotalPre));
    }

}
