package minifun;

import minifun.MiniFun.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/*
    Test Suite Post-Change Request.
    Copre Task 1 (TypeVar, PolyType, Substitution, TypeEnvironment),
    Task 2 (inst, gener, unify, occurs check) e Task 3 (inferenza e let-polymorphism).
 */
@Tag("cr01")
public class TypeCheckerPolymorphicTest {

    private TypeChecker typeChecker;
    private TypeEnvironment emptyGamma;

    @BeforeEach
    public void setUp() {
        typeChecker = new TypeChecker();
        emptyGamma = new TypeEnvironment();
    }

    @AfterEach
    public void tearDown() {
        typeChecker = null;
        emptyGamma = null;
    }

    private Type parseAndCheck(String sourceCode) {
        List<Token> tokens = Lexer.tokenize(sourceCode);
        Parser parser = new Parser(tokens);
        Expr ast = parser.parseExpr();
        return typeChecker.check(ast, emptyGamma);
    }

    // SEZIONE 1: TASK 1 - Substitution, PolyType e TypeEnvironment

    @Test
    @DisplayName("TC_POLY_01: Substitution.apply(Type) sostituisce le variabili mappate in un FunType")
    public void testTC_POLY_01_SubstitutionApplyOnFunType() {
        Substitution s = Substitution.singleton("a", new IntType());
        Type input = new FunType(new VarType("a"), new FunType(new VarType("b"), new BoolType()));
        Type expected = new FunType(new IntType(), new FunType(new VarType("b"), new BoolType()));
        assertEquals(expected, s.apply(input));
    }

    @Test
    @DisplayName("TC_POLY_02: Substitution.apply(PolyType) non sostituisce le variabili legate da forall")
    public void testTC_POLY_02_SubstitutionApplyOnPolyTypeRespectsBoundVars() {
        Substitution s = new Substitution(Map.of("a", new IntType(), "b", new BoolType()));
        PolyType poly = new PolyType(Set.of("a"), new FunType(new VarType("a"), new VarType("b")));
        PolyType expected = new PolyType(Set.of("a"), new FunType(new VarType("a"), new BoolType()));
        assertEquals(expected, s.apply(poly));
    }

    @Test
    @DisplayName("TC_POLY_03: Substitution.apply(PolyType) su politipo senza variabili quantificate")
    public void testTC_POLY_03_SubstitutionApplyOnMonomorphicPolyType() {
        Substitution s = Substitution.singleton("a", new IntType());
        PolyType mono = PolyType.fromMono(new VarType("a"));
        assertEquals(PolyType.fromMono(new IntType()), s.apply(mono));
    }

    @Test
    @DisplayName("TC_POLY_04: Composizione di sostituzioni S2.compose(S1) applica S1 poi S2")
    public void testTC_POLY_04_SubstitutionComposeOrder() {
        Substitution s1 = Substitution.singleton("a", new VarType("b"));
        Substitution s2 = Substitution.singleton("b", new IntType());
        Substitution composed = s2.compose(s1);
        assertAll(
                () -> assertEquals(new IntType(), composed.apply(new VarType("a"))),
                () -> assertEquals(new IntType(), composed.apply(new VarType("b")))
        );
    }

    @Test
    @DisplayName("TC_POLY_05: TypeEnvironment.applySubstitution aggiorna solo le variabili libere nel contesto")
    public void testTC_POLY_05_TypeEnvironmentApplySubstitution() {
        PolyType polyWithFree = new PolyType(Set.of("a"), new FunType(new VarType("a"), new VarType("b")));
        TypeEnvironment gamma = emptyGamma.extend("f", polyWithFree);

        TypeEnvironment updated = Substitution.singleton("b", new IntType()).apply(gamma);
        PolyType expected = new PolyType(Set.of("a"), new FunType(new VarType("a"), new IntType()));
        assertEquals(expected, updated.lookupPoly("f"));
    }

    @Test
    @DisplayName("TC_POLY_06: TypeEnvironment.freeTypeVars esclude le variabili legate dai quantificatori")
    public void testTC_POLY_06_TypeEnvironmentFreeTypeVars() {
        PolyType sigma1 = new PolyType(Set.of("a"), new FunType(new VarType("a"), new VarType("b")));
        PolyType sigma2 = PolyType.fromMono(new VarType("c"));
        TypeEnvironment gamma = emptyGamma.extend("f", sigma1).extend("x", sigma2);

        assertEquals(Set.of("b", "c"), gamma.freeTypeVars());
    }

    // SEZIONE 2: TASK 2 - Operatori fondamentali (inst, gener, unify)

    @Test
    @DisplayName("TC_POLY_07: inst su politipo senza variabili quantificate restituisce il monotipo invariato")
    public void testTC_POLY_07_InstOnMonomorphicPolyType() {
        Type mono = new FunType(new VarType("a"), new IntType());
        assertEquals(mono, typeChecker.inst(PolyType.fromMono(mono)));
    }

    @Test
    @DisplayName("TC_POLY_08: inst sostituisce le variabili quantificate con variabili fresche distinte")
    public void testTC_POLY_08_InstCreatesDistinctFreshVarsAndPreservesFreeVars() {
        PolyType sigma = new PolyType(Set.of("a"), new FunType(new VarType("a"), new VarType("freeVar")));

        FunType first = assertInstanceOf(FunType.class, typeChecker.inst(sigma));
        FunType second = assertInstanceOf(FunType.class, typeChecker.inst(sigma));

        assertAll(
                () -> assertNotEquals(first.left(), second.left()),
                () -> assertEquals(new VarType("freeVar"), first.right()),
                () -> assertEquals(new VarType("freeVar"), second.right())
        );
    }

    @Test
    @DisplayName("TC_POLY_09: gener con contesto vuoto quantifica tutte le variabili libere del tipo")
    public void testTC_POLY_09_GenerWithEmptyEnvironment() {
        Type tau = new FunType(new VarType("a"), new VarType("b"));
        PolyType generalized = typeChecker.gener(emptyGamma, tau);
        assertEquals(Set.of("a", "b"), generalized.quantifiedVars());
    }

    @Test
    @DisplayName("TC_POLY_10: gener esclude dalla quantificazione le variabili libere presenti in Gamma")
    public void testTC_POLY_10_GenerExcludesContextFreeVars() {
        TypeEnvironment gamma = emptyGamma.extend("x", new VarType("a"));
        Type tau = new FunType(new VarType("a"), new VarType("b"));
        PolyType generalized = typeChecker.gener(gamma, tau);

        assertEquals(Set.of("b"), generalized.quantifiedVars());
    }

    @Test
    @DisplayName("TC_POLY_11: unify tra tipi primitivi identici (int e bool) restituisce sostituzione vuota")
    public void testTC_POLY_11_UnifyIdenticalPrimitives() {
        assertAll(
                () -> assertEquals(Substitution.empty(), typeChecker.unify(new IntType(), new IntType())),
                () -> assertEquals(Substitution.empty(), typeChecker.unify(new BoolType(), new BoolType()))
        );
    }

    @Test
    @DisplayName("TC_POLY_12: unify di una variabile di tipo con se stessa restituisce sostituzione vuota")
    public void testTC_POLY_12_UnifySameTypeVarIdentity() {
        VarType alpha = new VarType("a");
        assertEquals(Substitution.empty(), typeChecker.unify(alpha, new VarType("a")));
    }

    @Test
    @DisplayName("TC_POLY_13: unify con TypeVar a sinistra lega la variabile al tipo concreto")
    public void testTC_POLY_13_UnifyTypeVarOnLeft() {
        Substitution s = typeChecker.unify(new VarType("a"), new IntType());
        assertEquals(Substitution.singleton("a", new IntType()), s);
    }

    @Test
    @DisplayName("TC_POLY_14: unify con TypeVar a destra (simmetria) lega la variabile al tipo concreto")
    public void testTC_POLY_14_UnifyTypeVarOnRight() {
        Substitution s = typeChecker.unify(new BoolType(), new VarType("a"));
        assertEquals(Substitution.singleton("a", new BoolType()), s);
    }

    @Test
    @DisplayName("TC_POLY_15: unify su FunType propaga i vincoli dei parametri ai tipi di ritorno")
    public void testTC_POLY_15_UnifyFunTypePropagatesLeftSubstitutionToRight() {
        Type f1 = new FunType(new VarType("a"), new VarType("a"));
        Type f2 = new FunType(new IntType(), new VarType("b"));

        Substitution s = typeChecker.unify(f1, f2);
        assertAll(
                () -> assertEquals(new IntType(), s.apply(new VarType("a"))),
                () -> assertEquals(new IntType(), s.apply(new VarType("b")))
        );
    }

    @Test
    @DisplayName("TC_POLY_16: unify su FunType rileva conflitto sul ritorno dopo propagazione dal parametro")
    public void testTC_POLY_16_UnifyFunTypeDetectsConflictAfterPropagation() {
        Type f1 = new FunType(new VarType("a"), new VarType("a"));
        Type f2 = new FunType(new IntType(), new BoolType());
        assertThrows(TypeException.class, () -> typeChecker.unify(f1, f2));
    }

    @Test
    @DisplayName("TC_POLY_17: unify lancia TypeException su tipi primitivi incompatibili")
    public void testTC_POLY_17_UnifyIncompatiblePrimitivesThrows() {
        assertThrows(TypeException.class, () -> typeChecker.unify(new IntType(), new BoolType()));
    }

    @Test
    @DisplayName("TC_POLY_18: unify applica l'Occurs Check bloccando tipi ricorsivi infiniti")
    public void testTC_POLY_18_UnifyOccursCheckRejectsInfiniteType() {
        VarType alpha = new VarType("a");
        Type infinite = new FunType(new IntType(), alpha);
        TypeException ex = assertThrows(TypeException.class, () -> typeChecker.unify(alpha, infinite));
        assertTrue(ex.getMessage().contains("Occurs check failed"));
    }


    // SEZIONE 3: TASK 3 - Type Inference e Let-Polymorphism (Classi Valide)

    @Test
    @DisplayName("TC_POLY_19: Inferenza funzione identità senza annotazioni (a -> a)")
    public void testTC_POLY_19_InferUnannotatedIdentityFunction() {
        Type result = parseAndCheck("fun x => x");
        FunType ft = assertInstanceOf(FunType.class, result);
        VarType alpha = assertInstanceOf(VarType.class, ft.left());
        assertEquals(alpha, ft.right());
    }

    @Test
    @DisplayName("TC_POLY_20: Inferenza funzione anonima senza annotazioni vincolata da operatore +")
    public void testTC_POLY_20_InferUnannotatedArithmeticFunction() {
        assertEquals(new FunType(new IntType(), new IntType()), parseAndCheck("fun x => x + 1"));
    }

    @Test
    @DisplayName("TC_POLY_21: Inferenza funzione di ordine superiore twice: (a -> a) -> (a -> a)")
    public void testTC_POLY_21_InferHigherOrderTwiceFunction() {
        Type result = parseAndCheck("fun f => fun x => f (f x)");
        FunType outer = assertInstanceOf(FunType.class, result);
        FunType paramF = assertInstanceOf(FunType.class, outer.left());
        FunType innerFun = assertInstanceOf(FunType.class, outer.right());
        VarType alpha = assertInstanceOf(VarType.class, paramF.left());

        assertAll(
                () -> assertEquals(alpha, paramF.right()),
                () -> assertEquals(alpha, innerFun.left()),
                () -> assertEquals(alpha, innerFun.right())
        );
    }

    @Test
    @DisplayName("TC_POLY_22: Let-Polymorphism su funzione identità istanziata su bool e int")
    public void testTC_POLY_22_ValidLetPolymorphismIdentity() {
        String code = "let id = fun x => x in if (id true) then (id 1) else 0";
        assertEquals(new IntType(), parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_POLY_23: Let-Polymorphism su funzione const a due parametri (forall a b. a -> b -> a)")
    public void testTC_POLY_23_ValidLetPolymorphismConst() {
        String code = "let const = fun x => fun y => x "
                + "in if ((const true) 1) then ((const 10) false) else 0";
        assertEquals(new IntType(), parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_POLY_24: Funzione ricorsiva letfun senza annotazioni (sintassi Fragment 4)")
    public void testTC_POLY_24_ValidUnannotatedRecursiveLetFun() {
        String code = "letfun sum n = if n == 0 then 0 else n + (sum (n - 1)) in sum 5";
        assertEquals(new IntType(), parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_POLY_25: Funzione polimorfica definita con letfun senza annotazioni")
    public void testTC_POLY_25_ValidPolymorphicLetFun() {
        String code = "letfun id x = x in if (id true) then (id 1) else 0";
        assertEquals(new IntType(), parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_POLY_26: Funzione ricorsiva divergente polimorfica (forall a b. a -> b)")
    public void testTC_POLY_26_ValidDivergingPolymorphicLetFun() {
        String code = "letfun loop x = loop x in if (loop 1) then (loop true) else 0";
        assertEquals(new IntType(), parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_POLY_27: Propagazione dei vincoli tra condizione e rami in IfExpr senza annotazioni")
    public void testTC_POLY_27_InferIfExprPropagatesConstraints() {
        Type expected = new FunType(new BoolType(), new FunType(new IntType(), new IntType()));
        assertEquals(expected, parseAndCheck("fun x => fun y => if x then y + 1 else y"));
    }

    @Test
    @DisplayName("TC_POLY_28: LetFunExpr con corpo funzionale indiretto (ramo non-FunExpr valido)")
    public void testTC_POLY_28_ValidLetFunWithIndirectFunctionBody() {
        String code = "letfun f = (let g = fun x => x in g) in f 5";
        assertEquals(new IntType(), parseAndCheck(code));
    }

    // SEZIONE 4: CLASSI NON VALIDE E CASI LIMITE SEMANTICI

    @Test
    @DisplayName("TC_POLY_29: Auto-applicazione (fun x => x x) rifiutata dall'Occurs Check")
    public void testTC_POLY_29_InvalidSelfApplicationOccursCheck() {
        TypeException ex = assertThrows(TypeException.class, () -> parseAndCheck("fun x => x x"));
        assertTrue(ex.getMessage().contains("Occurs check failed"));
    }

    @Test
    @DisplayName("TC_POLY_30: Parametro di lambda monomorfico usato su tipi diversi (no Rank-2)")
    public void testTC_POLY_30_InvalidPolymorphicUseOfLambdaParameter() {
        String code = "fun id => if (id true) then (id 1) else 0";
        assertThrows(TypeException.class, () -> parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_POLY_31: Variabile libera di scope esterno catturata da let non deve essere generalizzata")
    public void testTC_POLY_31_InvalidOverGeneralizationOfOuterFreeVar() {
        String code = "fun x => let y = x in if y then (x + 1) else 0";
        assertThrows(TypeException.class, () -> parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_POLY_32: Conflitto tra tipo inferito nella guardia e nel ramo then di IfExpr")
    public void testTC_POLY_32_InvalidIfExprCrossBranchConflict() {
        String code = "fun x => if x then (x + 1) else 0";
        assertThrows(TypeException.class, () -> parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_POLY_33: Errore di tipo in funzione ricorsiva letfun senza annotazioni")
    public void testTC_POLY_33_InvalidUnannotatedRecursiveLetFun() {
        String code = "letfun f x = if x == 0 then true else (f (x - 1)) + 1 in f 5";
        assertThrows(TypeException.class, () -> parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_POLY_34: LetFunExpr con corpo non funzionale (ramo non-FunExpr non valido)")
    public void testTC_POLY_34_InvalidLetFunWithNonFunctionBody() {
        assertThrows(TypeException.class, () -> parseAndCheck("letfun f = 5 in f"));
    }
}
