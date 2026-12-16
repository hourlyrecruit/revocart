# Plan RevoCart Marketplace


Here is the RevoCart business workflow as a flowchart. It shows how customers buy products, sell used mobiles, and how Admin manages the entire operation.

## 1\. Overall RevoCart system

[images]

```mermaid
flowchart TD
    A["RevoCart Platform"] --> B["BUYER"]
    A --> C["ADMIN"]

    B --> D["Buy Products"]
    B --> E["Sell Used Mobile"]

    D --> F["Product Catalog"]
    F --> G["Cart & Checkout"]
    G --> H["Order & Payment"]
    H --> I["Customer Receives Product"]

    E --> J["Submit Mobile Selling Request"]
    J --> K["Choose Visit Method"]
    K --> L["Home Visit"]
    K --> M["RevoCart Store Visit"]

    C --> N["Admin Management Portal"]
    N --> O["Manage Customers"]
    N --> P["Manage Selling Requests"]
    N --> Q["Manage Appointments"]
    N --> R["Inspect & Evaluate Device"]
    N --> S["Make Final Offer"]
    N --> T["Manage Collection"]
    N --> U["Manage Payment"]
```

## 2\. Customer buying workflow

(BUYER)

```mermaid
flowchart TD
    A["Customer Login"] --> B["Browse Products"]
    B --> C["Select Product"]
    C --> D["Add to Cart"]
    D --> E["Checkout"]
    E --> F["Make Payment"]
    F --> G["Order Confirmed"]
    G --> H["Product Delivery"]
    H --> I["My Orders"]
```

The customer buys products from RevoCart through the normal ecommerce process.

## 3\. Customer selling used mobile workflow

(BUYER)

```mermaid
flowchart TD
    A["Customer Login"] --> B["Sell Your Mobile"]
    B --> C["Enter Device Details"]
    C --> D["Upload Photos"]
    D --> E["Choose Home Visit or Store Visit"]
    E --> F["Submit Request"]
    F --> G["Request Created"]
    G --> H["Admin Reviews Request"]
    H --> I["Admin Contacts Customer"]
    I --> J["Schedule Appointment"]
    J --> K["Physical Device Inspection"]
    K --> L["Device Valuation"]
    L --> M["Final Offer to Customer"]
    M --> N{"Customer Decision"}
    N -->|Accept| O["Device Handover"]
    N -->|Reject| P["Request Closed"]
    O --> Q["RevoCart Processes Payment"]
    Q --> R["Payment Completed"]
    R --> S["Device Intake & Quality Process"]
    S --> T["Refurbishment if Required"]
    T --> U["Inventory / Resale Process"]
```

**Important\:** After RevoCart acquires the device, it must go through the required intake, inspection, quality, and refurbishment process before becoming available for resale.

## 4\. Admin workflow

(ADMIN)

```mermaid
flowchart TD
    A["Admin Login"] --> B["Admin Dashboard"]
    B --> C["Customer Management"]
    B --> D["Selling Request Management"]
    B --> E["Appointment Management"]
    B --> F["Device Inspection"]
    B --> G["Valuation & Offers"]
    B --> H["Device Collection"]
    B --> I["Payment Management"]
    B --> J["Reports & Analytics"]

    D --> K["Review Customer Request"]
    K --> L["Contact Customer"]
    L --> E
    E --> F
    F --> G
    G --> H
    H --> I
```

Admin handles all operational activities. There is no separate agent portal.

## 5\. Final role and permission structure

# RevoCart

One platform · Two roles

**BUYER**

---

- Buy products
- Sell used mobiles
- Track orders
- Track selling requests
- Accept/reject offers
- View payment history

**ADMIN**

---

- Manage customers
- Manage selling requests
- Schedule visits
- Inspect devices
- Make offers
- Manage collection/payments

**No AGENT role · No separate SELLER role**

## 6\. How the same customer account works

| Activity | Account role | Workflow |
|--------|--------|--------|
| Buy a mobile | BUYER | Buying |
| Buy accessories | BUYER | Buying |
| Sell an old mobile | BUYER | Used-mobile acquisition |
| Track purchase | BUYER | My Orders |
| Track sold mobile | BUYER | My Sell Requests |

The customer does not need a second account to sell a phone.

