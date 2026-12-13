# Order API

API REST para gerenciamento de pedidos construída com **Spring Boot 4.2** e **Java 25**, seguindo a **Arquitetura Hexagonal (Ports & Adapters)**. O domínio é completamente isolado de frameworks e a conformidade arquitetural é verificada automaticamente em cada build via **ArchUnit**.

---

## Índice

- [Tecnologias](#tecnologias)
- [Arquitetura](#arquitetura)
- [Estrutura de Pacotes](#estrutura-de-pacotes)
- [Domínio](#domínio)
- [Casos de Uso](#casos-de-uso)
- [API REST](#api-rest)
- [Executando o Projeto](#executando-o-projeto)
- [Testes](#testes)
- [Cobertura de Código](#cobertura-de-código)
- [Qualidade de Código](#qualidade-de-código)

---

## Tecnologias

| Tecnologia | Versão |
|---|---|
| Java | 25 |
| Spring Boot | 4.2.0 |
| Spring Web MVC | (gerenciado pelo Boot) |
| Spring Data JPA | (gerenciado pelo Boot) |
| H2 Database | (gerenciado pelo Boot) |
| ArchUnit | 1.4.1 |
| JaCoCo | 0.8.16 |
| Spotless / Google Java Format | 7.2.1 / 1.28.0 |
| Gradle | wrapper incluído |

---

## Arquitetura

O projeto segue a **Arquitetura Hexagonal**, também conhecida como _Ports & Adapters_. O objetivo é manter o núcleo de negócio completamente isolado de frameworks, banco de dados e interfaces externas.

```
┌─────────────────────────────────────────────────────────┐
│                     Infrastructure                       │
│                                                         │
│   ┌──────────────┐              ┌──────────────────┐    │
│   │  REST API    │              │  JPA / H2        │    │
│   │ (adapter in) │              │  (adapter out)   │    │
│   └──────┬───────┘              └────────┬─────────┘    │
│          │ port in                       │ port out      │
│   ┌──────▼───────────────────────────────▼─────────┐    │
│   │                  Application                    │    │
│   │            OrderApplicationService              │    │
│   └──────────────────────┬──────────────────────────┘    │
│                          │                               │
│              ┌───────────▼──────────┐                   │
│              │        Domain        │                   │
│              │  Order · OrderItem   │                   │
│              │  Money               │                   │
│              └──────────────────────┘                   │
└─────────────────────────────────────────────────────────┘
```

### Regras de dependência verificadas pelo ArchUnit

- O **domínio** não depende de nenhuma outra camada, nem de Spring ou JPA.
- A **aplicação** não depende da infraestrutura, nem de Spring ou JPA.
- As dependências fluem sempre de fora para dentro (infraestrutura → aplicação → domínio).

---

## Estrutura de Pacotes

```
src/main/java/com/par/order/api/
│
├── domain/model/
│   ├── Order.java                   # Agregado raiz
│   ├── OrderItem.java               # Entidade de item (record)
│   ├── Money.java                   # Value object monetário (record)
│   └── DomainRuleException.java     # Exceção de regra de negócio
│
├── application/
│   ├── OrderApplicationService.java # Orquestrador dos casos de uso
│   └── port/
│       ├── in/
│       │   ├── CreateOrderUseCase.java
│       │   ├── ConfirmOrderUseCase.java
│       │   └── GetOrderUseCase.java
│       └── out/
│           ├── OrderRepositoryPort.java
│           └── OrderEventPort.java
│
└── infrastructure/adapter/
    ├── config/
    │   └── OrderConfig.java          # Wiring dos beans Spring
    ├── in/web/
    │   ├── OrderController.java      # Controller REST
    │   └── RestExceptionHandler.java # Tratamento global de exceções
    └── out/
        ├── persistence/
        │   ├── OrderJpaAdapter.java          # Implementa OrderRepositoryPort
        │   ├── OrderJpaEntity.java           # Entidade JPA (tabela orders)
        │   ├── OrderItemJpaEntity.java       # Entidade JPA (tabela order_items)
        │   └── SpringDataOrderRepository.java
        └── event/
            └── LogOrderEventAdapter.java     # Implementa OrderEventPort (log)
```

---

## Domínio

### `Order` — Agregado raiz

Contém todas as regras de negócio relacionadas a pedidos.

**Estados possíveis:**

```
DRAFT ──► CONFIRMED
  │
  └──► CANCELLED
```

| Operação | Regra |
|---|---|
| `create(customerId)` | Cria um novo pedido em status `DRAFT` com UUID aleatório |
| `addItem(productId, quantity, unitPrice)` | Permitido apenas em `DRAFT` |
| `removeItem(productId)` | Permitido apenas em `DRAFT`; lança exceção se produto não encontrado |
| `confirm()` | Exige `DRAFT` e ao menos um item |
| `cancel()` | Permitido apenas em `DRAFT` |
| `calculateTotal()` | Soma os subtotais de todos os itens |

### `Money` — Value object

Encapsula `BigDecimal` com arredondamento a 2 casas decimais (`HALF_UP`). Nunca aceita valor negativo.

### `OrderItem` — record

Valida `productId` não-nulo, `quantity` positivo e `unitPrice` maior que zero. Calcula o subtotal via `unitPrice × quantity`.

---

## Casos de Uso

### `CreateOrderUseCase`

Cria um pedido com um ou mais itens.

```
Command(customerId, List<ItemCommand(productId, quantity, unitPrice)>)
  → Result(orderId, status, total)
```

### `ConfirmOrderUseCase`

Confirma um pedido existente em status `DRAFT`.

```
execute(orderId: UUID)
  → Result(orderId, status, total)
```

Publica um evento de confirmação via `OrderEventPort` após persistir.

### `GetOrderUseCase`

Recupera os detalhes de um pedido com seus itens.

```
execute(orderId: UUID)
  → Result(orderId, customerId, status, total, List<ItemResult>)
```

---

## API REST

Base URL: `http://localhost:8080/api/orders`

---

### `POST /api/orders` — Criar pedido

**Request body:**

```json
{
  "customerId": "cliente-123",
  "items": [
    {
      "productId": "produto-A",
      "quantity": 2,
      "unitPrice": 45.50
    }
  ]
}
```

> O campo `items` aceita o alias `itens` (suporte a payload em português).

**Response `201 Created`:**

```json
{
  "orderId": "550e8400-e29b-41d4-a716-446655440000",
  "status": "DRAFT",
  "total": 91.00
}
```

---

### `POST /api/orders/{orderId}/confirm` — Confirmar pedido

**Response `200 OK`:**

```json
{
  "orderId": "550e8400-e29b-41d4-a716-446655440000",
  "status": "CONFIRMED",
  "total": 91.00
}
```

---

### `GET /api/orders/{orderId}` — Buscar pedido

**Response `200 OK`:**

```json
{
  "orderId": "550e8400-e29b-41d4-a716-446655440000",
  "customerId": "cliente-123",
  "status": "CONFIRMED",
  "total": 91.00,
  "items": [
    {
      "productId": "produto-A",
      "quantity": 2,
      "unitPrice": 45.50,
      "subtotal": 91.00
    }
  ]
}
```

---

### Respostas de erro

Os erros seguem o formato **RFC 9457 (Problem Details)**:

```json
{
  "type": "about:blank",
  "title": "Business rule violation",
  "status": 422,
  "detail": "Cannot confirm an order with no items"
}
```

| Situação | HTTP Status |
|---|---|
| Violação de regra de negócio (`DomainRuleException`) | `422 Unprocessable Content` |
| Parâmetro inválido (`IllegalArgumentException`) | `400 Bad Request` |
| Falha na validação do body (`@Valid`) | `400 Bad Request` |

---

## Executando o Projeto

### Pré-requisitos

- **Java 25** instalado e configurado no `JAVA_HOME`
- Sem outros pré-requisitos (banco H2 em memória, sem Docker necessário)

### Build e execução

```bash
# Compilar o projeto
./gradlew build

# Executar a aplicação
./gradlew bootRun
```

A aplicação sobe na porta **8080**.

### Console H2

O console web do banco H2 está disponível em:

```
http://localhost:8080/h2-console
```

| Configuração | Valor |
|---|---|
| JDBC URL | `jdbc:h2:mem:dborders` |
| Usuário | `sa` |
| Senha | _(vazio)_ |

> O banco é recriado a cada restart da aplicação (`ddl-auto=create-drop`).

---

## Testes

```bash
# Executar todos os testes
./gradlew test
```

### Suítes de testes

| Teste | Tipo | O que verifica |
|---|---|---|
| `OrderTest` | Unitário (sem Spring) | Regras do agregado `Order`: ciclo de vida, cálculo de total, invariantes |
| `OrderApplicationServiceTest` | Integração leve (sem Spring) | Orquestração dos use cases com repositório in-memory e verificação de eventos |
| `OrderJpaAdapterTest` | Integração com Spring + H2 | Persistência e recuperação de pedidos preservando estado e itens |
| `HexagonalArchitectureTest` | Arquitetural (ArchUnit) | Conformidade das dependências entre camadas |
| `OrderApiApplicationTests` | Smoke test | Contexto Spring sobe sem erros |

---

## Cobertura de Código

O JaCoCo é configurado para gerar o relatório automaticamente após os testes e verificar uma cobertura mínima de **80%**.

```bash
# Executar testes e gerar relatório de cobertura
./gradlew test

# Verificar cobertura mínima (falha o build se < 80%)
./gradlew test jacocoTestCoverageVerification
```

O relatório HTML fica disponível em:

```
build/reports/jacoco/test/html/index.html
```

**Classes excluídas da análise:**
- `OrderApiApplication` (entry point sem lógica de negócio)
- Classes em `infrastructure/adapter/config/` (wiring do Spring)

---

## Qualidade de Código

O projeto usa **Spotless** com **Google Java Format** para formatação automática.

```bash
# Verificar formatação (usado no CI)
./gradlew spotlessCheck

# Aplicar formatação
./gradlew spotlessApply
```

A formatação é aplicada a todos os arquivos `src/**/*.java`.
