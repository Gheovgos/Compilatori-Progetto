package minifun;

import minifun.MiniFun.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class TypeCheckerBaselineTest {
    private TypeChecker typeChecker;
    private TypeEnvironment typeEnvironment;

    @BeforeEach
    public void setUp() {
        typeChecker = new TypeChecker();
        typeEnvironment = new TypeEnvironment();
    }

    @AfterEach
    public void tearDown() {
        typeChecker = null;
        typeEnvironment = null;
    }

    /*
     Driver: converte il codice sorgente in token con il lexer, costruisce l'AST con il parser
     ed esegue il typechecker partendo da un contesto dei tipi vuoto
     */
    private Type parseAndCheck(String sourceCode) {
        List<Token> tokens = Lexer.tokenize(sourceCode);
        Parser parser = new Parser(tokens);
        Expr ast = parser.parseExpr();
        return typeChecker.check(ast, typeEnvironment);
    }

    // Unit Testing intra-class su TypeEnvironment
    @Test
    @DisplayName("TC_BASE_01: Extend e lookup di una variabile definita in TypeEnvironment")
    public void testTC_BASE_01_TypeEnvironmentExtendAndLookup() {
        TypeEnvironment gamma1 = typeEnvironment.extend("x", new IntType());
        assertEquals(new IntType(), gamma1.lookup("x"));
    }

    @Test
    @DisplayName("TC_BASE_02: Immutabilità di TypeEnvironment dopo extend")
    public void testTC_BASE_02_TypeEnvironmentImmutability() {
        typeEnvironment.extend("x", new IntType());
        TypeException ex = assertThrows(TypeException.class, () -> typeEnvironment.lookup("x"));
        assertTrue(ex.getMessage().contains("Variable not defined: 'x'"));
    }

    @Test
    @DisplayName("TC_BASE_03: Shadowing lessicale in TypeEnvironment senza mutare il contesto padre")
    public void testTC_BASE_03_TypeEnvironmentLexicalShadowing() {
        TypeEnvironment gamma1 = typeEnvironment.extend("x", new IntType());
        TypeEnvironment gamma2 = gamma1.extend("x", new BoolType());
        assertAll(
                () -> assertEquals(new BoolType(), gamma2.lookup("x")),
                () -> assertEquals(new IntType(), gamma1.lookup("x"))
        );
    }

    // Testing black-box WECT (Classi valide)
    @Test
    @DisplayName("TC_BASE_04: Tipo primitivo letterale intero (IntExpr)")
    public void testTC_BASE_04_ValidIntLiteral() {
        assertEquals(new IntType(), parseAndCheck("32"));
    }

    @Test
    @DisplayName("TC_BASE_05: Tipo primitivo letterale booleano true (BoolExpr)")
    public void testTC_BASE_05_ValidBoolTrueLiteral() {
        assertEquals(new BoolType(), parseAndCheck("true"));
    }

    @Test
    @DisplayName("TC_BASE_06: Tipo primitivo letterale booleano false (BoolExpr)")
    public void testTC_BASE_06_ValidBoolFalseLiteral() {
        assertEquals(new BoolType(), parseAndCheck("false"));
    }

    @Test
    @DisplayName("TC_BASE_07: Operatore binario aritmetico somma (+) su operandi interi")
    public void testTC_BASE_07_ValidArithmeticAddition() {
        assertEquals(new IntType(), parseAndCheck("10 + 5"));
    }

    @Test
    @DisplayName("TC_BASE_08: Operatore binario aritmetico sottrazione (-) su operandi interi")
    public void testTC_BASE_08_ValidArithmeticSubtraction() {
        assertEquals(new IntType(), parseAndCheck("10 - 5"));
    }

    @Test
    @DisplayName("TC_BASE_09: Operatore binario aritmetico moltiplicazione (*) su operandi interi")
    public void testTC_BASE_09_ValidArithmeticMultiplication() {
        assertEquals(new IntType(), parseAndCheck("10 * 5"));
    }

    @Test
    @DisplayName("TC_BASE_10: Espressione aritmetica composta con parentesi")
    public void testTC_BASE_10_ValidNestedArithmeticExpression() {
        assertEquals(new IntType(), parseAndCheck("(2 + 3) * (10 - 4)"));
    }

    @Test
    @DisplayName("TC_BASE_11: Operatore binario relazionale uguaglianza (==) su operandi interi")
    public void testTC_BASE_11_ValidRelationalEquality() {
        assertEquals(new BoolType(), parseAndCheck("5 == 5"));
    }

    @Test
    @DisplayName("TC_BASE_12: Operatore binario relazionale minore (<) su operandi interi")
    public void testTC_BASE_12_ValidRelationalLessThan() {
        assertEquals(new BoolType(), parseAndCheck("3 < 10"));
    }

    @Test
    @DisplayName("TC_BASE_13: Costrutto condizionale if then else ben tipato con ritorno intero")
    public void testTC_BASE_13_ValidIfThenElseReturningInt() {
        assertEquals(new IntType(), parseAndCheck("if 3 < 5 then 100 else 200"));
    }

    @Test
    @DisplayName("TC_BASE_14: Costrutto condizionale if then else ben tipato con ritorno booleano")
    public void testTC_BASE_14_ValidIfThenElseReturningBool() {
        assertEquals(new BoolType(), parseAndCheck("if true then false else true"));
    }

    @Test
    @DisplayName("TC_BASE_15: Dichiarazione locale LetExpr e risoluzione VarExpr nello scope")
    public void testTC_BASE_15_ValidLetBindingAndVarLookup() {
        String code = "let x = 10 in let y = 20 in x + y";
        assertEquals(new IntType(), parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_BASE_16: Definizione di funzione anonima tipizzata FunExpr")
    public void testTC_BASE_16_ValidAnonymousFunctionDefinition() {
        Type expectedType = new FunType(new IntType(), new BoolType());
        assertEquals(expectedType, parseAndCheck("fun x : int => x == 0"));
    }

    @Test
    @DisplayName("TC_BASE_17: Applicazione diretta di funzione (AppExpr)")
    public void testTC_BASE_17_ValidDirectFunctionApplication() {
        assertEquals(new IntType(), parseAndCheck("(fun x : int => x + 1) 5"));
    }

    @Test
    @DisplayName("TC_BASE_18: Funzione di ordine superiore con currying (AppExpr)")
    public void testTC_BASE_18_ValidHigherOrderCurrying() {
        String higherOrder = "let add = fun x : int => (fun y : int => x + y) in (add 3) 4";
        assertEquals(new IntType(), parseAndCheck(higherOrder));
    }

    @Test
    @DisplayName("TC_BASE_19: Dichiarazione e applicazione di funzione ricorsiva LetFunExpr")
    public void testTC_BASE_19_ValidRecursiveLetFun() {
        // Funzione ricorsiva di esempio: calcola la somma di tutti i numeri interi da 0 a n
        String code = "letfun sumToZero : (int -> int) = "
                + "fun n : int => if n == 0 then 0 else n + (sumToZero (n - 1)) "
                + "in sumToZero 5";
        assertEquals(new IntType(), parseAndCheck(code));
    }

    // Testing black-box WECT (Classi non valide)
    @Test
    @DisplayName("TC_BASE_20: Errore per variabile non dichiarata nel contesto")
    public void testTC_BASE_20_InvalidUndefinedVariable() {
        String errorMsg = "Variable not defined: 'y' is not present in the context";
        TypeException e = assertThrows(TypeException.class, () -> parseAndCheck("y + 1"));
        assertTrue(e.getMessage().contains(errorMsg));
    }

    @Test
    @DisplayName("TC_BASE_21: Errore in operazione binaria con operando sx non intero")
    public void testTC_BASE_21_InvalidBinOpLeftOperandNotInt() {
        assertThrows(TypeException.class, () -> parseAndCheck("true + 23"));
    }

    @Test
    @DisplayName("TC_BASE_22: Errore in operazione binaria con operando dx non intero")
    public void testTC_BASE_22_InvalidBinOpRightOperandNotInt() {
        assertThrows(TypeException.class, () -> parseAndCheck("23 + false"));
    }

    @Test
    @DisplayName("TC_BASE_23: Errore in if per condizione non booleana")
    public void testTC_BASE_23_InvalidConditionNotBool() {
        assertThrows(TypeException.class, () -> parseAndCheck("if 10 + 2 then 1 else 0"));
    }

    @Test
    @DisplayName("TC_BASE_24: Errore in if per then ed else con tipo differente")
    public void testTC_BASE_24_InvalidIfBranchesTypeMismatch() {
        assertThrows(TypeException.class, () -> parseAndCheck("if true then 1 else false"));
    }

    @Test
    @DisplayName("TC_BASE_25: Errore in AppExpr per applicazione di un termine che non è una funzione")
    public void testTC_BASE_25_InvalidApplicationOfNonFunction() {
        assertThrows(TypeException.class, () -> parseAndCheck("let x = 5 in x 10"));
    }

    @Test
    @DisplayName("TC_BASE_26: Errore in AppExpr per argomento di tipo incompatibile con il parametro formale")
    public void testTC_BASE_26_InvalidApplicationArgumentTypeMismatch() {
        assertThrows(TypeException.class, () -> parseAndCheck("let f = fun x : int => x + 1 in f true"));
    }

    @Test
    @DisplayName("TC_BASE_27: Errore in LetFunExpr quando il tipo annotato non è una funzione")
    public void testTC_BASE_27_InvalidLetFunAnnotatedTypeNotFunction() {
        String code = "letfun f : int = fun x : int => x in f";
        assertThrows(TypeException.class, () -> parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_BASE_28: Errore in LetFunExpr quando il corpo non rispetta la firma annotata")
    public void testTC_BASE_28_InvalidLetFunBodyTypeMismatch() {
        // Dichiarata come (int -> bool) ma il corpo restituisce int (x + 1)
        String code = "letfun f : (int -> bool) = fun x : int => x + 1 in f 5";
        assertThrows(TypeException.class, () -> parseAndCheck(code));
    }


    // White-Box testing: structural coverage per rami non raggiungibili dal parser
    @Test
    @DisplayName("TC_BASE_29: Copertura ramo di default per operatore binario sconosciuto su AST")
    public void testTC_BASE_29_WhiteBoxUnknownOperator() {
        Expr invalidBinOp = new BinOpExpr("/", new IntExpr(10), new IntExpr(2));
        TypeException e = assertThrows(TypeException.class, () -> typeChecker.check(invalidBinOp, typeEnvironment));
        assertTrue(e.getMessage().contains("Unknown operator: /"));
    }

    @Test
    @DisplayName("TC_BASE_30: Copertura ramo di default per nodo Expr non supportato dal type checker")
    public void testTC_BASE_30_WhiteBoxUnsupportedExprNode() {
        Expr invalidExpr = new Expr() {};
        RuntimeException e = assertThrows(RuntimeException.class, () -> typeChecker.check(invalidExpr, typeEnvironment));
        assertTrue(e.getMessage().contains("Node not supported by the TypeChecker"));
    }


    // Casi limite semantici e interazioni tra regole
    @Test
    @DisplayName("TC_BASE_31: Funzione di ordine superiore passata come parametro (FunType in ingresso)")
    public void testTC_BASE_31_ValidHigherOrderFunctionAsParameter() {
        String code = "let apply = fun f : (int -> int) => (fun x : int => f x) "
                + "in (apply (fun y : int => y + 1)) 5";
        assertEquals(new IntType(), parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_BASE_32: Tipizzazione contestuale con cattura di variabile da scope esterno")
    public void testTC_BASE_32_ValidContextualTypingOuterVariable() {
        String code = "let y = 1 in fun x : int => x + y";
        assertEquals(new FunType(new IntType(), new IntType()), parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_BASE_33: Shadowing lessicale con cambio di tipo in LetExpr annidati")
    public void testTC_BASE_33_ValidLexicalShadowingInLetExpr() {
        assertEquals(new IntType(), parseAndCheck("let x = true in let x = 5 in x + 1"));
    }

    @Test
    @DisplayName("TC_BASE_34: Shadowing lessicale con cambio di tipo nel parametro di FunExpr")
    public void testTC_BASE_34_ValidLexicalShadowingInFunExpr() {
        assertEquals(new IntType(), parseAndCheck("let x = true in (fun x : int => x + 1) 5"));
    }

    @Test
    @DisplayName("TC_BASE_35: Isolamento dello scope (variabile di let interno non visibile all'esterno)")
    public void testTC_BASE_35_InvalidOutOfScopeAfterInnerLet() {
        String code = "let y = (let x = 5 in x) in x";
        assertThrows(TypeException.class, () -> parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_BASE_36: Errore di tipo nella chiamata ricorsiva interna di LetFunExpr")
    public void testTC_BASE_36_InvalidRecursiveCallArgumentInLetFun() {
        String code = "letfun f : (int -> int) = fun x : int => f true in f 5";
        assertThrows(TypeException.class, () -> parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_BASE_37: IfExpr con rami che restituiscono tipi funzione composti (FunType)")
    public void testTC_BASE_37_ValidIfReturningFunctionType() {
        String code = "if true then (fun x : int => x + 1) else (fun y : int => y * 2)";
        assertEquals(new FunType(new IntType(), new IntType()), parseAndCheck(code));
    }

    @Test
    @DisplayName("TC_BASE_38: Errore in BinOpExpr relazionale (==) applicato a due operandi booleani")
    public void testTC_BASE_38_InvalidEqualityOnBooleans() {
        assertThrows(TypeException.class, () -> parseAndCheck("true == false"));
    }
}